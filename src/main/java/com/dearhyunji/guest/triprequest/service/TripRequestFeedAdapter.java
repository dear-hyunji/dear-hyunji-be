package com.dearhyunji.guest.triprequest.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.guest.profile.domain.GuestProfile;
import com.dearhyunji.guest.profile.repository.GuestProfileRepository;
import com.dearhyunji.guest.triprequest.domain.Transport;
import com.dearhyunji.guest.triprequest.domain.TripPurpose;
import com.dearhyunji.guest.triprequest.domain.TripRequest;
import com.dearhyunji.guest.triprequest.domain.TripRequestRegion;
import com.dearhyunji.guest.triprequest.repository.TripRequestRepository;
import com.dearhyunji.planner.feed.service.port.FeedOrder;
import com.dearhyunji.planner.feed.service.port.FeedPosition;
import com.dearhyunji.planner.feed.service.port.FeedRequest;
import com.dearhyunji.planner.feed.service.port.FeedRequestReader;
import com.dearhyunji.planner.profile.service.port.PlannerProfileReader;

@Component
public class TripRequestFeedAdapter implements FeedRequestReader {

    private static final long NO_PROFILE = 0L;
    private static final List<Long> NOTHING_EXCLUDED = List.of(0L);

    private final TripRequestRepository tripRequestRepository;
    private final GuestProfileRepository guestProfileRepository;
    private final PlannerProfileReader plannerProfileReader;
    private final Clock clock;

    public TripRequestFeedAdapter(TripRequestRepository tripRequestRepository,
            GuestProfileRepository guestProfileRepository,
            PlannerProfileReader plannerProfileReader,
            Clock clock) {
        this.tripRequestRepository = tripRequestRepository;
        this.guestProfileRepository = guestProfileRepository;
        this.plannerProfileReader = plannerProfileReader;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeedRequest> findOpen(long plannerId, long regionId, FeedOrder order, FeedPosition after,
            Collection<Long> excludedIds, int limit) {
        LocalDateTime now = LocalDateTime.now(clock);
        long own = ownProfileId(plannerId);
        Collection<Long> excluded = excludedIds == null || excludedIds.isEmpty() ? NOTHING_EXCLUDED : excludedIds;
        List<Long> ids = switch (order) {
            case DEADLINE -> tripRequestRepository.findPlannerFeedIdsByDeadline(regionId, now, own, excluded,
                    after == null ? null : after.autoCloseAt(), after == null ? null : after.tripRequestId(),
                    Limit.of(limit));
            case LATEST -> tripRequestRepository.findPlannerFeedIdsByLatest(regionId, now, own, excluded,
                    after == null ? null : after.tripRequestId(), Limit.of(limit));
        };
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, TripRequest> byId = tripRequestRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(TripRequest::getId, Function.identity()));
        return ids.stream().map(id -> toFeedRequest(byId.get(id), regionId)).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> findOpenIds(long plannerId, long regionId) {
        return tripRequestRepository.findPlannerFeedIds(regionId, LocalDateTime.now(clock), ownProfileId(plannerId));
    }

    private long ownProfileId(long plannerId) {
        long accountId = plannerProfileReader.getByPlannerId(plannerId).accountId();
        return guestProfileRepository.findByAccountId(accountId).map(GuestProfile::getId).orElse(NO_PROFILE);
    }

    private static FeedRequest toFeedRequest(TripRequest request, long regionId) {
        TripRequestRegion row = request.getRegions().stream()
                .filter(region -> region.getRegionId() == regionId)
                .findFirst()
                .orElseThrow();
        List<String> mustKeep = Stream.concat(
                request.getExcludedTransports().stream().sorted().map(Transport::label).map(label -> label + " 안 탐"),
                request.getClarifications().stream().map(c -> c.getQuote() + " → " + c.getAnswer()))
                .toList();
        return new FeedRequest(request.getId(), row.getStartDate(), row.getEndDate(), request.getWomen(),
                request.getMen(), request.getBudgetPerPersonWon(),
                request.getPurposes().stream().map(TripPurpose::label).toList(), mustKeep, request.getNotes(),
                request.getAutoCloseAt());
    }
}
