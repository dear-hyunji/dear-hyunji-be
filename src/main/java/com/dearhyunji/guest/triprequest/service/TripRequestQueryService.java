package com.dearhyunji.guest.triprequest.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.common.pagination.CursorCodec;
import com.dearhyunji.common.pagination.CursorPage;
import com.dearhyunji.common.pagination.InvalidCursorErrorCode;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.profile.domain.GuestProfile;
import com.dearhyunji.guest.profile.domain.GuestProfileErrorCode;
import com.dearhyunji.guest.profile.repository.GuestProfileRepository;
import com.dearhyunji.guest.proposal.repository.UnlockRepository;
import com.dearhyunji.guest.triprequest.domain.Transport;
import com.dearhyunji.guest.triprequest.domain.TripPurpose;
import com.dearhyunji.guest.triprequest.domain.TripRequest;
import com.dearhyunji.guest.triprequest.domain.TripRequestRegion;
import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;
import com.dearhyunji.guest.triprequest.dto.ClarificationResponse;
import com.dearhyunji.guest.triprequest.dto.MyTripRequestResponse;
import com.dearhyunji.guest.triprequest.dto.TripRegionResponse;
import com.dearhyunji.guest.triprequest.dto.TripRequestCardResponse;
import com.dearhyunji.guest.triprequest.dto.TripRequestDetailResponse;
import com.dearhyunji.guest.triprequest.repository.TripRequestRepository;
import com.dearhyunji.guest.triprequest.service.port.TripRequestProposalPort;
import com.dearhyunji.region.dto.RegionGroupResponse;
import com.dearhyunji.region.service.RegionQueryService;
import com.dearhyunji.region.service.port.RegionReader;
import com.dearhyunji.region.service.port.RegionSnapshot;

// 의뢰서 조회(홈 피드·상세·내 목록).
// 제안 수는 Proposal(홍정현)이 생기면 Port로 받는다. 지금은 0.
@Service
public class TripRequestQueryService {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;
    private static final String FEED_SCOPE = "guest-feed";
    // 피드는 모집 중을 먼저 다 보여주고 그다음 마감. 여행 완료·종료는 피드에서 뺀다(Mock과 같은 규칙).
    private static final List<TripRequestStatus> FEED_PHASES = List.of(TripRequestStatus.OPEN, TripRequestStatus.CLOSED);

    private final TripRequestRepository tripRequestRepository;
    private final GuestProfileRepository guestProfileRepository;
    private final RegionReader regionReader;
    private final RegionQueryService regionQueryService;
    private final CursorCodec cursorCodec;
    private final TripRequestProposalPort proposalPort;
    private final UnlockRepository unlockRepository;
    private final Clock clock;

    public TripRequestQueryService(TripRequestRepository tripRequestRepository,
            GuestProfileRepository guestProfileRepository,
            RegionReader regionReader,
            RegionQueryService regionQueryService,
            CursorCodec cursorCodec,
            TripRequestProposalPort proposalPort,
            UnlockRepository unlockRepository,
            Clock clock) {
        this.tripRequestRepository = tripRequestRepository;
        this.guestProfileRepository = guestProfileRepository;
        this.regionReader = regionReader;
        this.regionQueryService = regionQueryService;
        this.cursorCodec = cursorCodec;
        this.proposalPort = proposalPort;
        this.unlockRepository = unlockRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public CursorPage<TripRequestCardResponse> feed(Long regionId, FeedSort sort, String cursor, Integer limit) {
        int size = limit == null ? DEFAULT_LIMIT : limit;
        if (size < 1 || size > MAX_LIMIT) {
            throw new ApiException(CommonErrorCode.BAD_REQUEST);
        }
        List<Long> regionIds = feedRegionIds(regionId);
        // scope에 정렬·지역을 넣어 서명 → 다른 정렬·지역의 cursor를 들고 오면 400.
        String scope = FEED_SCOPE + ":" + sort.name() + ":" + (regionId == null ? "all" : regionId);
        FeedPosition position = cursor == null || cursor.isBlank()
                ? FeedPosition.first()
                : FeedPosition.decode(cursorCodec.decode(cursor, scope, 3));

        // 한 건 더 읽어서 다음 페이지가 있는지 본다(count 쿼리 없이).
        List<Long> ids = new ArrayList<>();
        int phase = position.phase();
        FeedPosition from = position;
        while (phase < FEED_PHASES.size() && ids.size() <= size) {
            TripRequestStatus status = FEED_PHASES.get(phase);
            ids.addAll(findFeedIds(status, regionIds, sort, from, size + 1 - ids.size()));
            phase++;
            from = FeedPosition.startOf(phase);
        }

        boolean hasNext = ids.size() > size;
        List<TripRequest> requests = loadInOrder(ids.subList(0, Math.min(size, ids.size())));
        Map<Long, RegionSnapshot> regions = regionSnapshots(requests);
        Map<Long, Long> proposalCounts = proposalPort.countSubmitted(ids(requests));
        List<TripRequestCardResponse> items = requests.stream()
                .map(r -> card(r, regions, proposalCounts.getOrDefault(r.getId(), 0L)))
                .toList();
        String next = hasNext ? cursorCodec.encode(scope, FeedPosition.after(requests.getLast(), sort).encode()) : null;
        return new CursorPage<>(items, next);
    }

    // 조회수는 남이 볼 때만 +1: 내가 내 의뢰서를 새로고침해서 인기순이 올라가면 안 되니까.
    @Transactional
    public TripRequestDetailResponse detail(long accountId, long tripRequestId) {
        TripRequest request = tripRequestRepository.findById(tripRequestId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        Long viewerProfileId = guestProfileRepository.findByAccountId(accountId).map(GuestProfile::getId).orElse(null);
        boolean owner = request.isOwnedBy(viewerProfileId);
        if (!owner) {
            tripRequestRepository.increaseViewCount(tripRequestId);
            // UPDATE가 영속성 컨텍스트를 비웠으므로 올라간 조회수로 다시 읽는다.
            request = tripRequestRepository.findById(tripRequestId).orElseThrow();
        }
        Map<Long, RegionSnapshot> regions = regionSnapshots(List.of(request));
        long proposalCount = proposalPort.countSubmitted(tripRequestId);
        // 수정·삭제는 주인 + 모집 중 + 제안 0건일 때만(states.md).
        boolean editable = owner && request.isEditableAt(LocalDateTime.now(clock)) && proposalCount == 0;
        return new TripRequestDetailResponse(
                String.valueOf(request.getId()),
                regionResponses(request, regions),
                request.getStartDate(),
                request.getEndDate(),
                request.getWomen(),
                request.getMen(),
                request.getBudgetPerPersonWon(),
                purposeLabels(request),
                tags(request),
                request.getStatus(),
                proposalCount,
                request.getViewCount(),
                transportLabels(request),
                request.getNotes(),
                request.getClarifications().stream().map(c -> c.getQuote() + " → " + c.getAnswer()).toList(),
                request.getClarifications().stream()
                        .map(c -> new ClarificationResponse(c.getQuote(), c.getQuestion(), c.getAnswer()))
                        .toList(),
                request.getAutoCloseAt().atZone(TimeConfig.BUSINESS_ZONE).toOffsetDateTime(),
                editable);
    }

    // 내 것만 소유자 조건으로 조회(IDOR 방지). 의뢰서 수가 적어서 페이지 없이 전부.
    @Transactional(readOnly = true)
    public List<MyTripRequestResponse> myRequests(long accountId) {
        GuestProfile profile = guestProfileRepository.findByAccountId(accountId)
                .orElseThrow(() -> new ApiException(GuestProfileErrorCode.SETUP_REQUIRED));
        List<TripRequest> requests = loadInOrder(tripRequestRepository.findIdsByOwner(profile.getId()));
        if (requests.isEmpty()) {
            return List.of();
        }
        List<Long> ids = ids(requests);
        Map<Long, RegionSnapshot> regions = regionSnapshots(requests);
        Map<Long, Long> proposalCounts = proposalPort.countSubmitted(ids);
        Map<Long, Long> unreadCounts = proposalPort.countUnread(profile.getId(), ids);
        Map<Long, Long> unlockedCounts = unlockRepository
                .countUnlockedProposalsByTripRequest(profile.getId(), ids).stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));
        return requests.stream()
                .map(r -> new MyTripRequestResponse(String.valueOf(r.getId()), regionResponses(r, regions),
                        r.getStartDate(), r.getEndDate(), r.getStatus(),
                        proposalCounts.getOrDefault(r.getId(), 0L),
                        unreadCounts.getOrDefault(r.getId(), 0L),
                        unlockedCounts.getOrDefault(r.getId(), 0L)))
                .toList();
    }

    private static List<Long> ids(List<TripRequest> requests) {
        return requests.stream().map(TripRequest::getId).toList();
    }

    // null이면 전체. 상위 지역(REGION_GROUP) id면 그 아래 여행권역 전부, 여행권역 id면 그 하나.
    // 그룹→권역 목록은 Region Owner의 /api/regions와 같은 트리에서 읽는다(활성 권역만).
    private List<Long> feedRegionIds(Long regionId) {
        if (regionId == null) {
            return null;
        }
        String id = String.valueOf(regionId);
        for (RegionGroupResponse group : regionQueryService.getActiveRegionTree()) {
            if (group.id().equals(id)) {
                return group.travelZones().stream().map(zone -> Long.valueOf(zone.id())).toList();
            }
        }
        regionReader.getSelectableRegion(regionId);
        return List.of(regionId);
    }

    private List<Long> findFeedIds(TripRequestStatus status, List<Long> regionIds, FeedSort sort,
            FeedPosition from, int count) {
        boolean all = regionIds == null;
        // IN ()은 JPQL에서 안 되므로 전체일 때는 쓰이지 않는 값을 하나 넣는다.
        List<Long> ids = all || regionIds.isEmpty() ? List.of(-1L) : regionIds;
        return switch (sort) {
            case VIEWS -> tripRequestRepository.findFeedIdsByViews(status, all, ids, from.lastViews(),
                    from.lastId(), Limit.of(count));
            case LATEST -> tripRequestRepository.findFeedIdsByLatest(status, all, ids, from.lastId(),
                    Limit.of(count));
        };
    }

    // findAllById는 순서를 보장하지 않아서 id 순서대로 다시 맞춘다.
    private List<TripRequest> loadInOrder(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, TripRequest> byId = tripRequestRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(TripRequest::getId, Function.identity()));
        return ids.stream().map(byId::get).toList();
    }

    // 권역 이름은 Region Owner(홍정현) Port로. 같은 권역은 한 번만 묻는다(권역은 35개뿐).
    private Map<Long, RegionSnapshot> regionSnapshots(List<TripRequest> requests) {
        Map<Long, RegionSnapshot> snapshots = new HashMap<>();
        requests.stream()
                .flatMap(r -> r.getRegions().stream())
                .map(TripRequestRegion::getRegionId)
                .distinct()
                .forEach(id -> snapshots.put(id, regionReader.getRegion(id)));
        return snapshots;
    }

    private TripRequestCardResponse card(TripRequest r, Map<Long, RegionSnapshot> regions, long proposalCount) {
        return new TripRequestCardResponse(String.valueOf(r.getId()), regionResponses(r, regions),
                r.getStartDate(), r.getEndDate(), r.getWomen(), r.getMen(), r.getBudgetPerPersonWon(),
                purposeLabels(r), tags(r), r.getStatus(), proposalCount, r.getViewCount());
    }

    private static List<TripRegionResponse> regionResponses(TripRequest r, Map<Long, RegionSnapshot> regions) {
        return r.getRegions().stream()
                .sorted(Comparator.comparingInt(TripRequestRegion::getVisitOrder))
                .map(g -> {
                    RegionSnapshot s = regions.get(g.getRegionId());
                    return new TripRegionResponse(String.valueOf(g.getRegionId()), s.parentName(), s.name(),
                            g.getStartDate(), g.getEndDate());
                })
                .toList();
    }

    private static List<String> purposeLabels(TripRequest r) {
        return r.getPurposes().stream().map(TripPurpose::label).toList();
    }

    // 이동수단은 순서가 없으니 enum 순서로 고정 → 새로고침마다 순서가 바뀌지 않게.
    private static List<String> transportLabels(TripRequest r) {
        return r.getExcludedTransports().stream().sorted().map(Transport::label).toList();
    }

    // 카드 태그는 서버가 만든다: "렌터카 안 탐"처럼.
    private static List<String> tags(TripRequest r) {
        return transportLabels(r).stream().map(label -> label + " 안 탐").toList();
    }

    public enum FeedSort {
        VIEWS, LATEST;

        public static FeedSort from(String raw) {
            if (raw == null || raw.isBlank()) {
                return VIEWS;
            }
            return switch (raw) {
                case "views" -> VIEWS;
                case "latest" -> LATEST;
                default -> throw new ApiException(CommonErrorCode.BAD_REQUEST);
            };
        }
    }

    // cursor 안의 위치: 몇 번째 상태 구간(모집 중 → 마감)의 어디까지 봤는지.
    private record FeedPosition(int phase, Long lastViews, Long lastId) {

        static FeedPosition first() {
            return startOf(0);
        }

        static FeedPosition startOf(int phase) {
            return new FeedPosition(phase, null, null);
        }

        static FeedPosition after(TripRequest last, FeedSort sort) {
            int phase = FEED_PHASES.indexOf(last.getStatus());
            Long views = sort == FeedSort.VIEWS ? last.getViewCount() : null;
            return new FeedPosition(phase, views, last.getId());
        }

        List<String> encode() {
            return List.of(String.valueOf(phase), lastViews == null ? "-" : String.valueOf(lastViews),
                    String.valueOf(lastId));
        }

        static FeedPosition decode(List<String> values) {
            try {
                int phase = Integer.parseInt(values.get(0));
                Long views = "-".equals(values.get(1)) ? null : Long.valueOf(values.get(1));
                Long id = Long.valueOf(values.get(2));
                if (phase < 0 || phase >= FEED_PHASES.size()) {
                    throw new ApiException(InvalidCursorErrorCode.INVALID_CURSOR);
                }
                return new FeedPosition(phase, views, id);
            } catch (NumberFormatException e) {
                throw new ApiException(InvalidCursorErrorCode.INVALID_CURSOR);
            }
        }
    }
}
