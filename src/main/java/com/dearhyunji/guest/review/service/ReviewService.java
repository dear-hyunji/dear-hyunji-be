package com.dearhyunji.guest.review.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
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
import com.dearhyunji.guest.review.domain.ReviewWindow;
import com.dearhyunji.guest.review.dto.ReviewRequest;
import com.dearhyunji.guest.review.dto.ReviewTargetResponse;
import com.dearhyunji.guest.review.repository.ReviewRepository;
import com.dearhyunji.guest.triprequest.domain.TripRequest;
import com.dearhyunji.guest.triprequest.domain.TripRequestRegion;
import com.dearhyunji.guest.triprequest.repository.TripRequestRepository;
import com.dearhyunji.region.service.port.RegionReader;

@Service
public class ReviewService {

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
        switch (ReviewWindow.of(request.getEndDate(), request.getStatus(), LocalDate.now(clock))) {
            case NOT_OPEN -> {
                LocalDate opens = request.getEndDate().plusDays(1);
                throw new ApiException(ReviewErrorCode.REVIEW_NOT_OPEN.withMessage(
                        opens.getMonthValue() + "월 " + opens.getDayOfMonth() + "일부터 후기를 쓸 수 있어요."));
            }
            case CLOSED -> throw new ApiException(ReviewErrorCode.REVIEW_CLOSED);
            case OPEN -> {
            }
        }
        return request;
    }

    private static LocalDate deadline(TripRequest request) {
        return ReviewWindow.deadline(request.getEndDate());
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
