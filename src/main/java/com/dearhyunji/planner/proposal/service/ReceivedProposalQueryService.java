package com.dearhyunji.planner.proposal.service;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.common.security.SecurityErrorCode;
import com.dearhyunji.guest.profile.domain.GuestProfileErrorCode;
import com.dearhyunji.guest.profile.service.port.GuestProfileReader;
import com.dearhyunji.guest.profile.service.port.GuestProfileSnapshot;
import com.dearhyunji.guest.proposal.service.port.UnlockSummary;
import com.dearhyunji.guest.proposal.service.port.UnlockSummaryReader;
import com.dearhyunji.guest.review.service.port.LocalScore;
import com.dearhyunji.guest.review.service.port.LocalScoreReader;
import com.dearhyunji.guest.triprequest.service.port.TripRequestOwnerReader;
import com.dearhyunji.planner.proposal.domain.Proposal;
import com.dearhyunji.planner.proposal.dto.ProposalSummaryResponse;
import com.dearhyunji.planner.proposal.repository.ProposalReadRepository;
import com.dearhyunji.planner.proposal.repository.ProposalRepository;
import com.dearhyunji.planner.proposal.repository.ProposalSlotRepository;
import com.dearhyunji.planner.proposal.repository.SlotStats;
import com.dearhyunji.planner.subscription.domain.PlanType;
import com.dearhyunji.planner.subscription.service.port.PlannerPlanReader;
import com.dearhyunji.region.service.port.RegionReader;

/**
 * 여행자가 받은 제안서 목록(F-PRO-06). 의뢰서 주인만 본다. 임시저장은 빼고 제출·열람·기한 지난 제안서를 보여 준다.
 * 현지력·요금제·열람 요약·읽음·칸 통계를 모두 제안서 ID 목록으로 한 번씩 읽어 N+1을 피한다.
 */
@Service
public class ReceivedProposalQueryService {

    private static final LocalScore NO_SCORE = new LocalScore(50, 0);

    private final ProposalRepository proposalRepository;
    private final ProposalSlotRepository slotRepository;
    private final ProposalReadRepository readRepository;
    private final GuestProfileReader guestProfileReader;
    private final TripRequestOwnerReader ownerReader;
    private final UnlockSummaryReader unlockSummaryReader;
    private final LocalScoreReader localScoreReader;
    private final PlannerPlanReader plannerPlanReader;
    private final RegionReader regionReader;

    public ReceivedProposalQueryService(ProposalRepository proposalRepository,
            ProposalSlotRepository slotRepository,
            ProposalReadRepository readRepository,
            GuestProfileReader guestProfileReader,
            TripRequestOwnerReader ownerReader,
            UnlockSummaryReader unlockSummaryReader,
            LocalScoreReader localScoreReader,
            PlannerPlanReader plannerPlanReader,
            RegionReader regionReader) {
        this.proposalRepository = proposalRepository;
        this.slotRepository = slotRepository;
        this.readRepository = readRepository;
        this.guestProfileReader = guestProfileReader;
        this.ownerReader = ownerReader;
        this.unlockSummaryReader = unlockSummaryReader;
        this.localScoreReader = localScoreReader;
        this.plannerPlanReader = plannerPlanReader;
        this.regionReader = regionReader;
    }

    @Transactional(readOnly = true)
    public List<ProposalSummaryResponse> list(long accountId, long tripRequestId, ProposalListSort sort) {
        long guestProfileId = guestProfileReader.findByAccountId(accountId)
                .map(GuestProfileSnapshot::guestProfileId)
                .orElseThrow(() -> new ApiException(GuestProfileErrorCode.SETUP_REQUIRED));
        long ownerId = ownerReader.findOwnerGuestProfileId(tripRequestId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        if (ownerId != guestProfileId) {
            throw new ApiException(SecurityErrorCode.FORBIDDEN);
        }

        List<Proposal> proposals = proposalRepository.findSubmittedByTripRequest(tripRequestId);
        if (proposals.isEmpty()) {
            return List.of();
        }
        List<Long> proposalIds = proposals.stream().map(Proposal::getId).toList();
        List<Long> plannerIds = proposals.stream().map(Proposal::getPlannerId).distinct().toList();

        Map<Long, LocalScore> scores = localScoreReader.getLocalScores(plannerIds);
        Map<Long, PlanType> plans = plannerPlanReader.currentPlans(plannerIds);
        Map<Long, UnlockSummary> unlocks = unlockSummaryReader.summarizeUnlocks(guestProfileId, proposalIds);
        Set<Long> read = new HashSet<>(readRepository.findReadProposalIds(guestProfileId, proposalIds));
        Map<Long, SlotStats> stats = slotRepository.findSlotStats(proposalIds).stream()
                .collect(Collectors.toMap(SlotStats::proposalId, Function.identity()));
        Map<Long, String> regionNames = new HashMap<>();

        return proposals.stream()
                .sorted(sort.comparator(proposal -> scores.getOrDefault(proposal.getPlannerId(), NO_SCORE).score()))
                .map(proposal -> {
                    LocalScore score = scores.getOrDefault(proposal.getPlannerId(), NO_SCORE);
                    UnlockSummary unlock = unlocks.getOrDefault(proposal.getId(), UnlockSummary.NONE);
                    SlotStats slot = stats.getOrDefault(proposal.getId(), SlotStats.empty(proposal.getId()));
                    String regionName = regionNames.computeIfAbsent(proposal.getRegionId(),
                            id -> regionReader.getRegion(id).name());
                    return new ProposalSummaryResponse(
                            String.valueOf(proposal.getId()),
                            regionName + " 현지",
                            plans.getOrDefault(proposal.getPlannerId(), PlanType.BASIC) != PlanType.BASIC,
                            score.score(),
                            score.ratingCount(),
                            slot.slotCount(),
                            slot.blindCount(),
                            slot.passCount(),
                            slot.checkCount(),
                            unlock.fullPriceNow(proposal.getFullPrice()),
                            !read.contains(proposal.getId()) && !unlock.anyUnlocked());
                })
                .toList();
    }

    /** score: 현지력 높은 순(같으면 최신순). latest: 처음 제출한 시각 최신순. 다시 제출해도 순서가 바뀌지 않는다. */
    public enum ProposalListSort {
        SCORE, LATEST;

        public static ProposalListSort from(String raw) {
            if (raw == null || raw.isBlank()) {
                return SCORE;
            }
            return switch (raw) {
                case "score" -> SCORE;
                case "latest" -> LATEST;
                default -> throw new ApiException(CommonErrorCode.BAD_REQUEST);
            };
        }

        Comparator<Proposal> comparator(Function<Proposal, Integer> localScore) {
            Comparator<Proposal> latest = Comparator.comparing(Proposal::getFirstSubmittedAt)
                    .thenComparing(Proposal::getId)
                    .reversed();
            return this == LATEST
                    ? latest
                    : Comparator.comparing(localScore).reversed().thenComparing(latest);
        }
    }
}
