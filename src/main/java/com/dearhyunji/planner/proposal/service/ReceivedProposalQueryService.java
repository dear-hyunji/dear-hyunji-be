package com.dearhyunji.planner.proposal.service;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.guest.proposal.service.port.UnlockSummary;
import com.dearhyunji.guest.proposal.service.port.UnlockReader;
import com.dearhyunji.guest.proposal.service.port.UnlockSummaryReader;
import com.dearhyunji.guest.proposal.service.port.UnlockedSlots;
import com.dearhyunji.guest.review.service.port.LocalScore;
import com.dearhyunji.guest.review.service.port.LocalScoreReader;
import com.dearhyunji.guest.triprequest.service.port.TripRequestReader;
import com.dearhyunji.guest.triprequest.service.port.TripRequestView;
import com.dearhyunji.planner.proposal.domain.BadgeKind;
import com.dearhyunji.planner.proposal.domain.BadgeSource;
import com.dearhyunji.planner.proposal.domain.Proposal;
import com.dearhyunji.planner.proposal.domain.ProposalSlot;
import com.dearhyunji.planner.proposal.dto.ProposalDetailResponse.MapPos;
import com.dearhyunji.planner.proposal.dto.ProposalSummaryResponse;
import com.dearhyunji.planner.proposal.dto.ProposalSummaryResponse.RouteDay;
import com.dearhyunji.planner.proposal.dto.ProposalSummaryResponse.RoutePoint;
import com.dearhyunji.planner.proposal.repository.ProposalReadRepository;
import com.dearhyunji.planner.proposal.repository.ProposalRepository;
import com.dearhyunji.planner.proposal.repository.ProposalSlotRepository;
import com.dearhyunji.planner.proposal.repository.SlotStats;
import com.dearhyunji.planner.proposal.service.assist.FitScorer;
import com.dearhyunji.planner.proposal.service.assist.FitScorer.SlotFact;
import com.dearhyunji.planner.subscription.domain.PlanType;
import com.dearhyunji.planner.subscription.service.port.PlannerPlanReader;

/**
 * 여행자가 받은 제안서 목록(F-PRO-06). 의뢰서 주인만 본다. 임시저장은 빼고 제출·열람·기한 지난 제안서를 보여 준다.
 * 현지력·요금제·열람 요약·읽음·칸 통계를 모두 제안서 ID 목록으로 한 번씩 읽어 N+1을 피한다.
 * 봉한 카드용 동선 미리보기(routePreview)는 상세 mapPos와 같은 규칙으로 만들고, 읽음 기록은 남기지 않는다.
 * 맞춤순 점수가 없는 옛 제안서는 처음 볼 때 제출본 칸으로 코드 점수를 매겨 채운다(LLM은 부르지 않음).
 */
@Service
public class ReceivedProposalQueryService {

    private static final LocalScore NO_SCORE = new LocalScore(50, 0);
    private static final UnlockedSlots NONE_OPENED = new UnlockedSlots(false, Set.of());

    private final ProposalRepository proposalRepository;
    private final ProposalSlotRepository slotRepository;
    private final ProposalReadRepository readRepository;
    private final ReceivedProposalAccess access;
    private final UnlockReader unlockReader;
    private final UnlockSummaryReader unlockSummaryReader;
    private final LocalScoreReader localScoreReader;
    private final PlannerPlanReader plannerPlanReader;
    private final TripRequestReader tripRequestReader;

    public ReceivedProposalQueryService(ProposalRepository proposalRepository,
            ProposalSlotRepository slotRepository,
            ProposalReadRepository readRepository,
            ReceivedProposalAccess access,
            UnlockReader unlockReader,
            UnlockSummaryReader unlockSummaryReader,
            LocalScoreReader localScoreReader,
            PlannerPlanReader plannerPlanReader,
            TripRequestReader tripRequestReader) {
        this.proposalRepository = proposalRepository;
        this.slotRepository = slotRepository;
        this.readRepository = readRepository;
        this.access = access;
        this.unlockReader = unlockReader;
        this.unlockSummaryReader = unlockSummaryReader;
        this.localScoreReader = localScoreReader;
        this.plannerPlanReader = plannerPlanReader;
        this.tripRequestReader = tripRequestReader;
    }

    @Transactional
    public List<ProposalSummaryResponse> list(long accountId, long tripRequestId, ProposalListSort sort) {
        long guestProfileId = access.guestProfileId(accountId);
        access.requireOwner(guestProfileId, tripRequestId);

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
        Map<Long, List<ProposalSlot>> slotsByProposal = slotRepository
                .findByProposalIdInOrderByDayNoAscSortOrderAsc(proposalIds).stream()
                .collect(Collectors.groupingBy(ProposalSlot::getProposalId));
        Map<Long, UnlockedSlots> opened = unlockReader.getUnlockedSlots(guestProfileId, proposalIds);
        Map<Long, String> labels = new HashMap<>();
        Map<Long, Integer> fitScores = fitScores(tripRequestId, proposals, slotsByProposal);

        ToIntFunction<Proposal> localScore = proposal -> scores.getOrDefault(proposal.getPlannerId(), NO_SCORE).score();
        Predicate<Proposal> premium = proposal ->
                plans.getOrDefault(proposal.getPlannerId(), PlanType.BASIC) != PlanType.BASIC;
        ToIntFunction<Proposal> fitScore = proposal -> Math.clamp(fitScores.get(proposal.getId()), 0, 100);
        return proposals.stream()
                .sorted(sort.comparator(localScore, premium, fitScore))
                .map(proposal -> {
                    LocalScore score = scores.getOrDefault(proposal.getPlannerId(), NO_SCORE);
                    UnlockSummary unlock = unlocks.getOrDefault(proposal.getId(), UnlockSummary.NONE);
                    SlotStats slot = stats.getOrDefault(proposal.getId(), SlotStats.empty(proposal.getId()));
                    return new ProposalSummaryResponse(
                            String.valueOf(proposal.getId()),
                            labels.computeIfAbsent(proposal.getRegionId(), access::plannerLabel),
                            premium.test(proposal),
                            score.score(),
                            score.ratingCount(),
                            slot.slotCount(),
                            slot.blindCount(),
                            slot.passCount(),
                            slot.checkCount(),
                            unlock.fullPriceNow(proposal.getFullPrice()),
                            !read.contains(proposal.getId()) && !unlock.anyUnlocked(),
                            FitScorer.grade(fitScore.applyAsInt(proposal)),
                            fitScore.applyAsInt(proposal),
                            routePreview(slotsByProposal.getOrDefault(proposal.getId(), List.of()),
                                    opened.getOrDefault(proposal.getId(), NONE_OPENED)));
                })
                .toList();
    }

    /** 제안서 ID별 맞춤순 점수. 비어 있는 옛 제안서는 제출본 칸으로 코드 점수만 매겨(100점 환산) 한 번 저장한다. */
    private Map<Long, Integer> fitScores(long tripRequestId, List<Proposal> proposals,
            Map<Long, List<ProposalSlot>> slots) {
        Map<Long, Integer> fitScores = new HashMap<>();
        List<Proposal> missing = proposals.stream().filter(proposal -> proposal.getFitScore() == null).toList();
        proposals.stream().filter(proposal -> proposal.getFitScore() != null)
                .forEach(proposal -> fitScores.put(proposal.getId(), proposal.getFitScore()));
        if (missing.isEmpty()) {
            return fitScores;
        }
        Map<Long, TripRequestView> views = new HashMap<>();
        for (Proposal proposal : missing) {
            TripRequestView view = views.computeIfAbsent(proposal.getRegionId(),
                    regionId -> tripRequestReader.findForProposal(tripRequestId, regionId).orElse(null));
            int fit = view == null ? 0 : backfillScore(view, slots.getOrDefault(proposal.getId(), List.of()));
            proposalRepository.fillFitScore(proposal.getId(), fit);
            fitScores.put(proposal.getId(), fit);
        }
        return fitScores;
    }

    /** 상세와 같은 지도 범위(제안서 전체 칸, 열린 칸 기준)로 Day별 칸 위치를 칸 순서대로 준다. */
    private static List<RouteDay> routePreview(List<ProposalSlot> slots, UnlockedSlots opened) {
        if (slots.isEmpty()) {
            return List.of();
        }
        Set<Long> openIds = new HashSet<>();
        slots.stream().filter(slot -> !slot.isBlind() || opened.isUnlocked(slot.getId()))
                .forEach(slot -> openIds.add(slot.getId()));
        ProposalMapFrame frame = ProposalMapFrame.of(slots, openIds);
        Map<Integer, List<RoutePoint>> byDay = new LinkedHashMap<>();
        for (ProposalSlot slot : slots) {
            boolean open = openIds.contains(slot.getId());
            MapPos position = frame.position(slot, open);
            byDay.computeIfAbsent(slot.getDayNo(), day -> new ArrayList<>())
                    .add(new RoutePoint(position.x(), position.y(), open));
        }
        List<RouteDay> days = new ArrayList<>();
        byDay.forEach((day, points) -> days.add(new RouteDay(day, points)));
        return days;
    }

    private static int backfillScore(TripRequestView view, List<ProposalSlot> slots) {
        List<SlotFact> facts = slots.stream()
                .map(slot -> {
                    boolean aiFlagged = slot.getBadgeSource() == BadgeSource.AI && !slot.isAiUnchecked();
                    return new SlotFact(slot.getDayNo(), slot.getCategory(), aiFlagged,
                            aiFlagged && slot.getBadgeKind() == BadgeKind.PASS);
                })
                .toList();
        int dayCount = (int) ChronoUnit.DAYS.between(view.regionStartDate(), view.regionEndDate()) + 1;
        return FitScorer.combine(FitScorer.codeScore(view.purposes(), dayCount, facts), OptionalInt.empty());
    }

    /**
     * fit(기본): 요청 반영도(1점 단위) 높은 순 → 현지력 높은 순 → 프리미엄 먼저 → 최신순.
     * score: 현지력 높은 순(같으면 최신순). latest: 처음 제출한 시각 최신순. 다시 제출해도 순서가 바뀌지 않는다.
     */
    public enum ProposalListSort {
        FIT, SCORE, LATEST;

        public static ProposalListSort from(String raw) {
            if (raw == null || raw.isBlank()) {
                return FIT;
            }
            return switch (raw) {
                case "fit" -> FIT;
                case "score" -> SCORE;
                case "latest" -> LATEST;
                default -> throw new ApiException(CommonErrorCode.BAD_REQUEST);
            };
        }

        Comparator<Proposal> comparator(ToIntFunction<Proposal> localScore, Predicate<Proposal> premium,
                ToIntFunction<Proposal> fitScore) {
            Comparator<Proposal> latest = Comparator.comparing(Proposal::getFirstSubmittedAt)
                    .thenComparing(Proposal::getId)
                    .reversed();
            Comparator<Proposal> byLocalScore = Comparator.comparingInt(localScore).reversed();
            return switch (this) {
                case LATEST -> latest;
                case SCORE -> byLocalScore.thenComparing(latest);
                case FIT -> Comparator.comparingInt(fitScore).reversed()
                        .thenComparing(byLocalScore)
                        .thenComparing(Comparator.comparing(premium::test).reversed())
                        .thenComparing(latest);
            };
        }
    }
}
