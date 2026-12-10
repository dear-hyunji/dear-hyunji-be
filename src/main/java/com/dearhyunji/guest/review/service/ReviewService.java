package com.dearhyunji.guest.review.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.guest.profile.domain.GuestProfileErrorCode;
import com.dearhyunji.guest.profile.service.port.GuestProfileReader;
import com.dearhyunji.guest.profile.service.port.GuestProfileSnapshot;
import com.dearhyunji.guest.proposal.domain.Unlock;
import com.dearhyunji.guest.proposal.repository.UnlockRepository;
import com.dearhyunji.guest.review.domain.Review;
import com.dearhyunji.guest.review.domain.ReviewErrorCode;
import com.dearhyunji.guest.review.dto.ReviewRequest;
import com.dearhyunji.guest.review.dto.ReviewTargetResponse;
import com.dearhyunji.guest.review.repository.ReviewRepository;
import com.dearhyunji.guest.review.service.port.LocalScore;
import com.dearhyunji.guest.review.service.port.LocalScoreReader;
import com.dearhyunji.guest.triprequest.domain.TripRequest;
import com.dearhyunji.guest.triprequest.domain.TripRequestRegion;
import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;
import com.dearhyunji.guest.triprequest.repository.TripRequestRepository;
import com.dearhyunji.guest.triprequest.service.TripRequestStatusBatch;
import com.dearhyunji.region.service.port.RegionReader;

@Service
public class ReviewService implements LocalScoreReader {

    public static final int PRIOR_SCORE = 50;
    public static final int PRIOR_WEIGHT = 5;

    private final ReviewRepository reviewRepository;
    private final UnlockRepository unlockRepository;
    private final TripRequestRepository tripRequestRepository;
    private final RegionReader regionReader;
    private final GuestProfileReader guestProfileReader;
    private final TransactionTemplate writeTransaction;
    private final Clock clock;

    public ReviewService(ReviewRepository reviewRepository,
            UnlockRepository unlockRepository,
            TripRequestRepository tripRequestRepository,
            RegionReader regionReader,
            GuestProfileReader guestProfileReader,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this.reviewRepository = reviewRepository;
        this.unlockRepository = unlockRepository;
        this.tripRequestRepository = tripRequestRepository;
        this.regionReader = regionReader;
        this.guestProfileReader = guestProfileReader;
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public ReviewTargetResponse reviewTarget(long accountId, long proposalId) {
        long guestProfileId = guestProfileId(accountId);
        Unlock unlock = paidUnlock(guestProfileId, proposalId);
        TripRequest request = writableRequest(unlock);
        if (reviewRepository.existsByGuestProfileIdAndProposalId(guestProfileId, proposalId)) {
            throw new ApiException(ReviewErrorCode.ALREADY_REVIEWED);
        }
        return new ReviewTargetResponse(String.valueOf(proposalId), title(request), deadline(request));
    }

    public void write(long accountId, long proposalId, ReviewRequest body) {
        long guestProfileId = guestProfileId(accountId);
        Integer score = body == null ? null : body.score();
        String text = body == null ? null : body.text();
        try {
            writeTransaction.executeWithoutResult(status -> insert(guestProfileId, proposalId, score, text, true));
        } catch (DataIntegrityViolationException raced) {
            try {
                writeTransaction.executeWithoutResult(
                        status -> insert(guestProfileId, proposalId, score, text, false));
            } catch (DataIntegrityViolationException again) {
                throw new ApiException(ReviewErrorCode.ALREADY_REVIEWED);
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, LocalScore> getLocalScores(List<Long> plannerIds) {
        if (plannerIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, LocalScore> scores = new HashMap<>();
        plannerIds.forEach(id -> scores.put(id, new LocalScore(PRIOR_SCORE, 0)));
        reviewRepository.sumCountedScores(Set.copyOf(plannerIds)).forEach(row -> {
            long count = (Long) row[1];
            long sum = ((Number) row[2]).longValue();
            scores.put((Long) row[0], new LocalScore(bayesian(sum, count), count));
        });
        return scores;
    }

    static int bayesian(long sum, long count) {
        return (int) Math.round((double) (PRIOR_SCORE * PRIOR_WEIGHT + sum) / (PRIOR_WEIGHT + count));
    }

    private void insert(long guestProfileId, long proposalId, Integer score, String text, boolean countable) {
        Unlock unlock = paidUnlock(guestProfileId, proposalId);
        writableRequest(unlock);
        if (reviewRepository.existsByGuestProfileIdAndProposalId(guestProfileId, proposalId)) {
            throw new ApiException(ReviewErrorCode.ALREADY_REVIEWED);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        boolean counted = countable && !reviewRepository.existsByGuestProfileIdAndPlannerIdAndScoreMonth(
                guestProfileId, unlock.getPlannerId(), now.toLocalDate().withDayOfMonth(1));
        reviewRepository.saveAndFlush(Review.write(guestProfileId, proposalId, unlock.getPlannerId(),
                unlock.getTripRequestId(), score, text, counted, now));
    }

    private Unlock paidUnlock(long guestProfileId, long proposalId) {
        return unlockRepository.findPaidUnlocks(guestProfileId, proposalId).stream()
                .findFirst()
                .orElseThrow(() -> new ApiException(ReviewErrorCode.NOT_UNLOCKED));
    }

    private TripRequest writableRequest(Unlock unlock) {
        TripRequest request = tripRequestRepository.findById(unlock.getTripRequestId())
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        LocalDate today = LocalDate.now(clock);
        if (!request.getEndDate().isBefore(today)) {
            throw new ApiException(ReviewErrorCode.REVIEW_NOT_OPEN);
        }
        if (request.getStatus() == TripRequestStatus.ENDED || today.isAfter(deadline(request))) {
            throw new ApiException(ReviewErrorCode.REVIEW_CLOSED);
        }
        return request;
    }

    private static LocalDate deadline(TripRequest request) {
        return request.getEndDate().plusDays(TripRequestStatusBatch.REVIEW_DAYS);
    }

    private String title(TripRequest request) {
        String zones = request.getRegions().stream()
                .sorted(Comparator.comparingInt(TripRequestRegion::getVisitOrder))
                .map(region -> regionReader.getRegion(region.getRegionId()).name())
                .collect(Collectors.joining(" → "));
        return zones + " · " + request.getStartDate() + " ~ " + request.getEndDate();
    }

    private long guestProfileId(long accountId) {
        return guestProfileReader.findByAccountId(accountId)
                .map(GuestProfileSnapshot::guestProfileId)
                .orElseThrow(() -> new ApiException(GuestProfileErrorCode.SETUP_REQUIRED));
    }
}
