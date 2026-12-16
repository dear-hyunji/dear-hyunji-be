package com.dearhyunji.planner.feed.service;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.common.pagination.CursorCodec;
import com.dearhyunji.common.pagination.InvalidCursorErrorCode;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.planner.feed.dto.FeedItemResponse;
import com.dearhyunji.planner.feed.dto.FeedSummaryResponse;
import com.dearhyunji.planner.feed.service.port.FeedOrder;
import com.dearhyunji.planner.feed.service.port.FeedPosition;
import com.dearhyunji.planner.feed.service.port.FeedRequest;
import com.dearhyunji.planner.feed.service.port.FeedRequestReader;
import com.dearhyunji.planner.library.service.PlaceLibraryQueryService;
import com.dearhyunji.planner.profile.dto.PlannerRegionResponse;
import com.dearhyunji.planner.profile.service.port.RegisteredRegionReader;
import com.dearhyunji.planner.profile.service.port.RegisteredRegionSnapshot;
import com.dearhyunji.planner.proposal.domain.Proposal;
import com.dearhyunji.planner.proposal.repository.ProposalRepository;

/**
 * 현지 홈 의뢰서 피드. 내 활동 권역 줄이 있는 모집 중 의뢰서를 마감 임박순·최신순으로 cursor 페이지로 준다.
 * 의뢰서 내용은 TripRequest Port로, 제안 수·내 제안서는 Proposal에서 채운다.
 */
@Service
public class PlannerFeedService {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;
    /** 자동 마감까지 이만큼 이하로 남으면 마감 임박. */
    public static final Duration URGENT_WITHIN = Duration.ofHours(48);

    private static final String SCOPE = "planner-feed";
    private static final String NONE = "-";

    private final RegisteredRegionReader registeredRegionReader;
    private final FeedRequestReader feedRequestReader;
    private final ProposalRepository proposalRepository;
    private final PlaceLibraryQueryService placeLibraryQueryService;
    private final CursorCodec cursorCodec;
    private final Clock clock;

    public PlannerFeedService(RegisteredRegionReader registeredRegionReader,
            FeedRequestReader feedRequestReader,
            ProposalRepository proposalRepository,
            PlaceLibraryQueryService placeLibraryQueryService,
            CursorCodec cursorCodec,
            Clock clock) {
        this.registeredRegionReader = registeredRegionReader;
        this.feedRequestReader = feedRequestReader;
        this.proposalRepository = proposalRepository;
        this.placeLibraryQueryService = placeLibraryQueryService;
        this.cursorCodec = cursorCodec;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public FeedSummaryResponse feed(long plannerId, String sort, boolean hideProposed, String cursor, Integer limit) {
        FeedOrder order = order(sort);
        int size = limit == null ? DEFAULT_LIMIT : limit;
        if (size < 1 || size > MAX_LIMIT) {
            throw new ApiException(CommonErrorCode.BAD_REQUEST);
        }
        RegisteredRegionSnapshot region = registeredRegionReader.getRegisteredRegion(plannerId);
        // 정렬·숨기기·권역을 서명에 넣어 다른 조건의 cursor를 들고 오면 400.
        String scope = SCOPE + ":" + plannerId + ":" + region.regionId() + ":" + order.name() + ":" + hideProposed;
        FeedPosition after = cursor == null || cursor.isBlank() ? null : decode(cursorCodec.decode(cursor, scope, 2));

        Map<Long, Long> myProposals = myProposalIdsByRequest(plannerId);
        List<FeedRequest> rows = feedRequestReader.findOpen(plannerId, region.regionId(), order, after,
                hideProposed ? myProposals.keySet() : Set.of(), size + 1);
        boolean hasNext = rows.size() > size;
        List<FeedRequest> page = rows.subList(0, Math.min(size, rows.size()));

        List<Long> openIds = feedRequestReader.findOpenIds(plannerId, region.regionId());
        List<Long> countTargets = new ArrayList<>(openIds);
        page.forEach(row -> countTargets.add(row.tripRequestId()));
        Map<Long, Long> proposalCounts = submittedCounts(countTargets);
        long zeroProposalCount = openIds.stream().filter(id -> !proposalCounts.containsKey(id)).count();

        LocalDateTime now = LocalDateTime.now(clock);
        PlannerRegionResponse regionResponse = new PlannerRegionResponse(region.groupName(), region.regionName());
        List<FeedItemResponse> items = page.stream()
                .map(row -> item(row, regionResponse, proposalCounts, myProposals, now))
                .toList();
        String next = hasNext ? cursorCodec.encode(scope, encode(page.getLast(), order)) : null;
        return new FeedSummaryResponse(openIds.size(), zeroProposalCount,
                placeLibraryQueryService.activeCount(plannerId), items, next);
    }

    private static FeedOrder order(String sort) {
        if (sort == null || sort.isBlank() || sort.equals("deadline")) {
            return FeedOrder.DEADLINE;
        }
        if (sort.equals("latest")) {
            return FeedOrder.LATEST;
        }
        throw new ApiException(CommonErrorCode.BAD_REQUEST);
    }

    /** 이 현지가 제출한 제안서(임시저장 제외)를 의뢰서별로. 같은 의뢰서에 여러 개면 가장 최근 것. */
    private Map<Long, Long> myProposalIdsByRequest(long plannerId) {
        Map<Long, Long> byRequest = new HashMap<>();
        for (Proposal proposal : proposalRepository.findSubmittedByPlanner(plannerId)) {
            byRequest.putIfAbsent(proposal.getTripRequestId(), proposal.getId());
        }
        return byRequest;
    }

    private Map<Long, Long> submittedCounts(List<Long> tripRequestIds) {
        Map<Long, Long> counts = new HashMap<>();
        if (tripRequestIds.isEmpty()) {
            return counts;
        }
        for (Object[] row : proposalRepository.countSubmittedByTripRequestIds(Set.copyOf(tripRequestIds))) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return counts;
    }

    private static FeedItemResponse item(FeedRequest row, PlannerRegionResponse region, Map<Long, Long> counts,
            Map<Long, Long> myProposals, LocalDateTime now) {
        Long myProposalId = myProposals.get(row.tripRequestId());
        boolean urgent = !row.autoCloseAt().isAfter(now.plus(URGENT_WITHIN));
        return new FeedItemResponse(
                String.valueOf(row.tripRequestId()),
                region,
                row.startDate(),
                row.endDate(),
                row.women(),
                row.men(),
                row.budgetPerPersonWon(),
                row.purposes(),
                row.mustKeep(),
                row.notes(),
                counts.getOrDefault(row.tripRequestId(), 0L),
                row.autoCloseAt().atZone(TimeConfig.BUSINESS_ZONE).toOffsetDateTime(),
                urgent,
                myProposalId == null ? null : String.valueOf(myProposalId));
    }

    private static List<String> encode(FeedRequest last, FeedOrder order) {
        String closeAt = order == FeedOrder.DEADLINE ? last.autoCloseAt().toString() : NONE;
        return List.of(closeAt, String.valueOf(last.tripRequestId()));
    }

    private static FeedPosition decode(List<String> values) {
        try {
            LocalDateTime closeAt = NONE.equals(values.get(0)) ? null : LocalDateTime.parse(values.get(0));
            return new FeedPosition(closeAt, Long.parseLong(values.get(1)));
        } catch (DateTimeParseException | NumberFormatException e) {
            throw new ApiException(InvalidCursorErrorCode.INVALID_CURSOR);
        }
    }
}
