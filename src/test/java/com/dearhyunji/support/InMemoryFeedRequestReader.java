package com.dearhyunji.support;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.guest.triprequest.domain.Transport;
import com.dearhyunji.guest.triprequest.domain.TripPurpose;
import com.dearhyunji.guest.triprequest.domain.TripRequest;
import com.dearhyunji.guest.triprequest.domain.TripRequestRegion;
import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;
import com.dearhyunji.guest.triprequest.repository.TripRequestRepository;
import com.dearhyunji.planner.feed.service.port.FeedOrder;
import com.dearhyunji.planner.feed.service.port.FeedPosition;
import com.dearhyunji.planner.feed.service.port.FeedRequest;
import com.dearhyunji.planner.feed.service.port.FeedRequestReader;

/** 조석래 구현 전까지 쓰는 테스트용 구현. 의뢰서를 전부 읽어 메모리에서 거른다. 구현이 들어오면 지운다. */
@Component
public class InMemoryFeedRequestReader implements FeedRequestReader {

    private static final Comparator<TripRequest> DEADLINE = Comparator.comparing(TripRequest::getAutoCloseAt)
            .thenComparing(TripRequest::getId);
    private static final Comparator<TripRequest> LATEST = Comparator.comparing(TripRequest::getId).reversed();

    private final TripRequestRepository tripRequestRepository;
    private final JdbcTemplate jdbcTemplate;

    public InMemoryFeedRequestReader(TripRequestRepository tripRequestRepository, JdbcTemplate jdbcTemplate) {
        this.tripRequestRepository = tripRequestRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional(readOnly = true)
    public List<FeedRequest> findOpen(long plannerId, long regionId, FeedOrder order, FeedPosition after,
            Collection<Long> excludedIds, int limit) {
        return open(plannerId, regionId)
                .filter(request -> !excludedIds.contains(request.getId()))
                .filter(request -> after == null || isAfter(request, order, after))
                .sorted(order == FeedOrder.DEADLINE ? DEADLINE : LATEST)
                .limit(limit)
                .map(request -> toFeedRequest(request, regionId))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> findOpenIds(long plannerId, long regionId) {
        return open(plannerId, regionId).map(TripRequest::getId).toList();
    }

    private Stream<TripRequest> open(long plannerId, long regionId) {
        Long plannerAccountId = jdbcTemplate.queryForObject(
                "select account_id from planner_profiles where id = ?", Long.class, plannerId);
        return tripRequestRepository.findAll().stream()
                .filter(request -> request.getStatus() == TripRequestStatus.OPEN)
                .filter(request -> row(request, regionId).isPresent())
                .filter(request -> !plannerAccountId.equals(jdbcTemplate.queryForObject(
                        "select account_id from guest_profiles where id = ?", Long.class,
                        request.getGuestProfileId())));
    }

    private static boolean isAfter(TripRequest request, FeedOrder order, FeedPosition after) {
        if (order == FeedOrder.LATEST) {
            return request.getId() < after.tripRequestId();
        }
        int byTime = request.getAutoCloseAt().compareTo(after.autoCloseAt());
        return byTime > 0 || (byTime == 0 && request.getId() > after.tripRequestId());
    }

    private static Optional<TripRequestRegion> row(TripRequest request, long regionId) {
        return request.getRegions().stream().filter(region -> region.getRegionId() == regionId).findFirst();
    }

    private static FeedRequest toFeedRequest(TripRequest request, long regionId) {
        TripRequestRegion row = row(request, regionId).orElseThrow();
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
