package com.dearhyunji.guest.triprequest;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.triprequest.dto.ClarifyAnswerInput;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.planner.feed.service.port.FeedOrder;
import com.dearhyunji.planner.feed.service.port.FeedPosition;
import com.dearhyunji.planner.feed.service.port.FeedRequest;
import com.dearhyunji.planner.feed.service.port.FeedRequestReader;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
class TripRequestFeedAdapterTest {

    @Autowired
    FeedRequestReader reader;

    @Autowired
    TripRequestCommandService commandService;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    long zone;
    long otherZone;
    LocalDate base;

    @BeforeEach
    void setUp() {
        zone = jdbcTemplate.queryForObject(
                "select id from regions where type = 'TRAVEL_ZONE' and active = true order by id desc limit 1 offset 12",
                Long.class);
        otherZone = guestFixture.travelZoneId();
        base = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(20);
    }

    @Test
    void 권역_줄이_있는_모집_중_의뢰서만_주고_그_권역_줄_기간과_조건을_담는다() {
        long accountId = guest("feed-adapter-fields");
        long requestId = commandService.create(accountId, new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(otherZone), base, base.plusDays(1)),
                        new TripRegionInput(String.valueOf(zone), base.plusDays(1), base.plusDays(3))),
                2, 1, List.of("먹거리", "힐링"), 150000, List.of("택시", "렌터카"), "매운 거 못 먹어요",
                List.of(new ClarifyAnswerInput("매운 거", "얼마나 못 드세요?", "신라면도 못 먹어요")), null));
        long otherZoneOnly = request("feed-adapter-other", otherZone, base);
        long closed = request("feed-adapter-closed", zone, base);
        jdbcTemplate.update("update trip_requests set status = 'CLOSED' where id = ?", closed);
        long planner = planner("feed-adapter-fields-planner");

        List<FeedRequest> rows = mine(reader.findOpen(planner, zone, FeedOrder.LATEST, null, Set.of(), 100),
                requestId, otherZoneOnly, closed);

        assertThat(rows).extracting(FeedRequest::tripRequestId).containsExactly(requestId);
        FeedRequest row = rows.getFirst();
        assertThat(row.startDate()).isEqualTo(base.plusDays(1));
        assertThat(row.endDate()).isEqualTo(base.plusDays(3));
        assertThat(row.women()).isEqualTo(2);
        assertThat(row.men()).isEqualTo(1);
        assertThat(row.budgetPerPersonWon()).isEqualTo(150000);
        assertThat(row.purposes()).containsExactly("먹거리", "힐링");
        assertThat(row.mustKeep()).containsExactly("렌터카 안 탐", "택시 안 탐", "매운 거 → 신라면도 못 먹어요");
        assertThat(row.notes()).isEqualTo("매운 거 못 먹어요");
        assertThat(row.autoCloseAt()).isEqualTo(base.plusDays(3).atTime(23, 59));
        assertThat(reader.findOpenIds(planner, zone)).contains(requestId).doesNotContain(otherZoneOnly, closed);
    }

    @Test
    void 자기_의뢰서와_숨길_의뢰서와_자동_마감_시각이_지난_의뢰서는_뺀다() {
        long self = request("feed-adapter-self", zone, base);
        long hidden = request("feed-adapter-hidden", zone, base);
        long due = request("feed-adapter-due", zone, base);
        jdbcTemplate.update("update trip_requests set auto_close_at = ? where id = ?",
                TripRequestStatusBatchTest.asStored(LocalDateTime.now(TimeConfig.BUSINESS_ZONE).minusMinutes(1)),
                due);
        long visible = request("feed-adapter-visible", zone, base);
        long planner = plannerOf(accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, "feed-adapter-self"));

        List<FeedRequest> rows = mine(reader.findOpen(planner, zone, FeedOrder.DEADLINE, null, Set.of(hidden), 100),
                self, hidden, due, visible);

        assertThat(rows).extracting(FeedRequest::tripRequestId).containsExactly(visible);
        assertThat(reader.findOpenIds(planner, zone)).contains(hidden, visible).doesNotContain(self, due);
    }

    @Test
    void 마감_임박순과_최신순으로_위치_다음부터_빠짐없이_읽는다() {
        long late = request("feed-adapter-page-1", zone, base.plusDays(5));
        long early = request("feed-adapter-page-2", zone, base);
        long sameAsEarly = request("feed-adapter-page-3", zone, base);
        long middle = request("feed-adapter-page-4", zone, base.plusDays(2));
        List<Long> mine = List.of(late, early, sameAsEarly, middle);
        long planner = planner("feed-adapter-page-planner");

        assertThat(readAll(planner, FeedOrder.DEADLINE, mine)).containsExactly(early, sameAsEarly, middle, late);
        assertThat(readAll(planner, FeedOrder.LATEST, mine)).containsExactly(middle, sameAsEarly, early, late);
    }

    private List<Long> readAll(long planner, FeedOrder order, List<Long> mine) {
        List<Long> seen = new ArrayList<>();
        FeedPosition after = null;
        for (int page = 0; page < 1000; page++) {
            List<FeedRequest> rows = reader.findOpen(planner, zone, order, after, Set.of(), 2);
            if (rows.isEmpty()) {
                break;
            }
            rows.stream().map(FeedRequest::tripRequestId).filter(mine::contains).forEach(seen::add);
            FeedRequest last = rows.getLast();
            after = new FeedPosition(order == FeedOrder.DEADLINE ? last.autoCloseAt() : null, last.tripRequestId());
        }
        return seen;
    }

    private static List<FeedRequest> mine(List<FeedRequest> rows, Long... ids) {
        Set<Long> wanted = Set.of(ids);
        return rows.stream().filter(row -> wanted.contains(row.tripRequestId())).toList();
    }

    private long guest(String providerId) {
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, providerId);
        guestFixture.guestProfile(providerId);
        return accountId;
    }

    private long request(String providerId, long regionId, LocalDate start) {
        return commandService.create(guest(providerId), new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(regionId), start, start.plusDays(1))),
                1, 1, List.of("먹거리"), 100000, List.of(), "", List.of(), null));
    }

    private long planner(String providerId) {
        return plannerOf(accountLinkService.findOrCreateAccount(AuthProvider.NAVER, providerId));
    }

    private long plannerOf(long accountId) {
        LocalDateTime now = LocalDateTime.now(TimeConfig.BUSINESS_ZONE);
        jdbcTemplate.update("insert into planner_profiles "
                        + "(account_id, region_id, onboarded_at, region_changed_at, created_at, updated_at) "
                        + "values (?, ?, ?, ?, ?, ?)",
                accountId, zone, now, now, now, now);
        return jdbcTemplate.queryForObject("select id from planner_profiles where account_id = ?", Long.class,
                accountId);
    }
}
