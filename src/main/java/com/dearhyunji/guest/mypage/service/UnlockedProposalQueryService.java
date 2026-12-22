package com.dearhyunji.guest.mypage.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.guest.mypage.dto.UnlockedProposalResponse;
import com.dearhyunji.guest.profile.domain.GuestProfileErrorCode;
import com.dearhyunji.guest.profile.service.port.GuestProfileReader;
import com.dearhyunji.guest.profile.service.port.GuestProfileSnapshot;
import com.dearhyunji.guest.proposal.domain.Unlock;
import com.dearhyunji.guest.proposal.domain.UnlockScope;
import com.dearhyunji.guest.proposal.repository.UnlockRepository;
import com.dearhyunji.guest.proposal.service.port.ProposalCard;
import com.dearhyunji.guest.proposal.service.port.ProposalCardReader;
import com.dearhyunji.guest.review.domain.ReviewWindow;
import com.dearhyunji.guest.review.repository.ReviewRepository;
import com.dearhyunji.guest.triprequest.domain.TripPurpose;
import com.dearhyunji.guest.triprequest.domain.TripRequest;
import com.dearhyunji.guest.triprequest.domain.TripRequestRegion;
import com.dearhyunji.guest.triprequest.repository.TripRequestRepository;
import com.dearhyunji.region.service.port.RegionReader;

@Service
public class UnlockedProposalQueryService {

    private final GuestProfileReader guestProfileReader;
    private final UnlockRepository unlockRepository;
    private final ReviewRepository reviewRepository;
    private final TripRequestRepository tripRequestRepository;
    private final ProposalCardReader proposalCardReader;
    private final RegionReader regionReader;
    private final Clock clock;

    public UnlockedProposalQueryService(GuestProfileReader guestProfileReader,
            UnlockRepository unlockRepository,
            ReviewRepository reviewRepository,
            TripRequestRepository tripRequestRepository,
            ProposalCardReader proposalCardReader,
            RegionReader regionReader,
            Clock clock) {
        this.guestProfileReader = guestProfileReader;
        this.unlockRepository = unlockRepository;
        this.reviewRepository = reviewRepository;
        this.tripRequestRepository = tripRequestRepository;
        this.proposalCardReader = proposalCardReader;
        this.regionReader = regionReader;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<UnlockedProposalResponse> list(long accountId) {
        long guestProfileId = guestProfileReader.findByAccountId(accountId)
                .map(GuestProfileSnapshot::guestProfileId)
                .orElseThrow(() -> new ApiException(GuestProfileErrorCode.SETUP_REQUIRED));

        Map<Long, List<Unlock>> byProposal = new LinkedHashMap<>();
        for (Unlock unlock : unlockRepository.findByGuestProfileIdOrderByIdDesc(guestProfileId)) {
            byProposal.computeIfAbsent(unlock.getProposalId(), id -> new ArrayList<>()).add(unlock);
        }
        if (byProposal.isEmpty()) {
            return List.of();
        }
        List<Long> proposalIds = List.copyOf(byProposal.keySet());
        Set<Long> tripIds = byProposal.values().stream()
                .map(unlocks -> unlocks.getFirst().getTripRequestId())
                .collect(Collectors.toSet());
        Map<Long, TripRequest> trips = tripRequestRepository.findAllById(tripIds).stream()
                .collect(Collectors.toMap(TripRequest::getId, Function.identity()));
        Map<Long, ProposalCard> cards = proposalCardReader.getProposalCards(proposalIds);
        Set<Long> paid = new HashSet<>(unlockRepository.findPaidProposalIds(guestProfileId));
        Set<Long> reviewed = new HashSet<>(reviewRepository.findReviewedProposalIds(guestProfileId));
        Map<Long, String> regionNames = new HashMap<>();
        LocalDate today = LocalDate.now(clock);

        List<UnlockedProposalResponse> rows = new ArrayList<>();
        for (Long proposalId : proposalIds) {
            List<Unlock> unlocks = byProposal.get(proposalId);
            TripRequest trip = trips.get(unlocks.getFirst().getTripRequestId());
            ProposalCard card = cards.get(proposalId);
            if (trip == null || card == null) {
                continue;
            }
            String unlockedLabel = unlockedLabel(
                    unlocks.stream().anyMatch(unlock -> unlock.getScope() == UnlockScope.ALL),
                    unlocks.size(), card.blindCount());
            String plannerLabel = regionName(regionNames, card.regionId()) + " 현지";
            LocalDateTime unlockedAt = unlocks.getFirst().getCreatedAt();
            boolean isReviewed = reviewed.contains(proposalId);
            boolean reviewable = !isReviewed && paid.contains(proposalId)
                    && ReviewWindow.of(trip.getEndDate(), trip.getStatus(), today) == ReviewWindow.OPEN;
            rows.add(new UnlockedProposalResponse(
                    String.valueOf(proposalId),
                    String.valueOf(trip.getId()),
                    title(trip, regionNames),
                    summary(trip, plannerLabel) + "\n장소 " + card.placeCount() + "곳 · "
                            + monthDay(unlockedAt.toLocalDate()) + " " + unlockedLabel,
                    unlockedLabel,
                    reviewable,
                    isReviewed));
        }
        return rows;
    }

    /**
     * 칸 하나씩 열어 가린 칸을 모두 열었으면 상세의 "모든 칸을 열었어요"와 맞게 모두 열람으로 보인다(QA 1222).
     * "칸 1개 열기"만 보이면 아직 열 칸이 남은 것처럼 읽힌다.
     */
    static String unlockedLabel(boolean allScope, int unlockCount, int blindCount) {
        if (allScope) {
            return "전체 열기";
        }
        if (blindCount > 0 && unlockCount >= blindCount) {
            return "칸 " + unlockCount + "개 열어 모두 열람";
        }
        return "칸 " + unlockCount + "개 열기";
    }

    private String regionName(Map<Long, String> regionNames, long regionId) {
        return regionNames.computeIfAbsent(regionId, id -> regionReader.getRegion(id).name());
    }

    private String title(TripRequest trip, Map<Long, String> regionNames) {
        String zones = trip.getRegions().stream()
                .sorted(Comparator.comparingInt(TripRequestRegion::getVisitOrder))
                .map(region -> regionName(regionNames, region.getRegionId()))
                .collect(Collectors.joining(" → "));
        long nights = ChronoUnit.DAYS.between(trip.getStartDate(), trip.getEndDate());
        return zones + " " + nights + "박 " + (nights + 1) + "일 · " + monthDay(trip.getStartDate()) + " ~ "
                + monthDay(trip.getEndDate());
    }

    private static String summary(TripRequest trip, String plannerLabel) {
        List<String> parts = new ArrayList<>();
        if (trip.getWomen() > 0) {
            parts.add("여성 " + trip.getWomen() + "명");
        }
        if (trip.getMen() > 0) {
            parts.add("남성 " + trip.getMen() + "명");
        }
        String purposes = trip.getPurposes().stream().map(TripPurpose::label).collect(Collectors.joining("·"));
        if (!purposes.isEmpty()) {
            parts.add(purposes);
        }
        parts.add(plannerLabel + " 제안");
        return String.join(" · ", parts);
    }

    private static String monthDay(LocalDate date) {
        return date.getMonthValue() + "." + String.format("%02d", date.getDayOfMonth());
    }
}
