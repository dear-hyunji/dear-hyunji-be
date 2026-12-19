package com.dearhyunji.planner.feed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.profile.dto.SetupRequest;
import com.dearhyunji.guest.profile.service.GuestSetupService;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.planner.feed.dto.FeedItemResponse;
import com.dearhyunji.planner.feed.dto.FeedSummaryResponse;
import com.dearhyunji.planner.feed.service.PlannerFeedService;
import com.dearhyunji.planner.profile.service.PlannerProfileService;
import com.dearhyunji.support.GuestFixture;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class PlannerFeedIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    PlannerFeedService feedService;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    PlannerProfileService plannerProfileService;

    @Autowired
    TripRequestCommandService tripRequestCommandService;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    GuestSetupService guestSetupService;

    @Autowired
    JdbcTemplate jdbcTemplate;

    long zone;
    long otherZone;
    LocalDate base;

    @BeforeEach
    void setUp() {
        // 다른 테스트가 쓰는 권역(앞쪽, 뒤에서 0~7·12번째)과 겹치지 않게 뒤에서 9·10번째 권역을 쓴다.
        List<Long> zones = jdbcTemplate.queryForList(
                "select id from regions where type = 'TRAVEL_ZONE' and active = true order by id desc limit 2 offset 9",
                Long.class);
        zone = zones.get(0);
        otherZone = zones.get(1);
        base = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(20);
    }

    @Test
    void 내_권역의_모집_중_의뢰서만_주고_내_제안서와_제안_수를_채우며_집계는_권역_전체다() throws Exception {
        long plannerAccount = account();
        long plannerId = plannerProfileService.onboard(plannerAccount, zone).plannerId();
        FeedSummaryResponse before = feedService.feed(plannerId, null, false, null, 100);

        long proposed = request(guest(), zone, base.plusDays(3));
        long zeroProposals = request(guest(), zone, base.plusDays(1));
        long otherPlannersOnly = request(guest(), zone, base.plusDays(2));
        long closed = request(guest(), zone, base.plusDays(4));
        jdbcTemplate.update("update trip_requests set status = 'CLOSED' where id = ?", closed);
        long elsewhere = request(guest(), otherZone, base.plusDays(1));
        // 현지 본인이 여행자로 쓴 의뢰서는 피드에 안 나온다.
        guestSetupService.setUp(plannerAccount, new SetupRequest("feedself", String.valueOf(zone), true, true, true, false));
        long own = request(plannerAccount, zone, base.plusDays(1));

        long otherPlanner = plannerProfileService.onboard(account(), zone).plannerId();
        long myProposal = proposal(plannerId, proposed, zone, "SUBMITTED");
        proposal(otherPlanner, proposed, zone, "LOCKED");
        proposal(otherPlanner, otherPlannersOnly, zone, "SUBMITTED");
        long thirdPlanner = plannerProfileService.onboard(account(), zone).plannerId();
        proposal(thirdPlanner, zeroProposals, zone, "DRAFT");

        FeedSummaryResponse feed = feedService.feed(plannerId, null, false, null, 100);

        List<String> ids = ids(feed.items());
        assertThat(ids).contains(id(proposed), id(zeroProposals), id(otherPlannersOnly))
                .doesNotContain(id(closed), id(elsewhere), id(own));
        assertThat(feed.openCount() - before.openCount()).isEqualTo(3);
        assertThat(feed.zeroProposalCount() - before.zeroProposalCount()).isEqualTo(1);
        assertThat(feed.libraryCount()).isZero();

        FeedItemResponse mine = find(feed, proposed);
        assertThat(mine.proposalCount()).isEqualTo(2);
        assertThat(mine.myProposalId()).isEqualTo(id(myProposal));
        assertThat(mine.startDate()).isEqualTo(base.plusDays(3));
        assertThat(mine.endDate()).isEqualTo(base.plusDays(4));
        assertThat(mine.purposes()).containsExactly("먹거리", "힐링");
        assertThat(mine.mustKeep()).containsExactly("렌터카 안 탐");
        assertThat(mine.region().travelZone()).isNotBlank();
        // 임시저장은 제안 수에도, 내 제안서에도 안 든다.
        assertThat(find(feed, zeroProposals).proposalCount()).isZero();
        assertThat(find(feed, zeroProposals).myProposalId()).isNull();

        FeedSummaryResponse hidden = feedService.feed(plannerId, null, true, null, 100);
        assertThat(ids(hidden.items())).doesNotContain(id(proposed)).contains(id(zeroProposals));
        // 숨기기는 목록만 바꾸고 권역 전체 집계는 그대로다.
        assertThat(hidden.openCount()).isEqualTo(feed.openCount());
    }

    @Test
    void 마감_임박순과_최신순을_cursor로_끝까지_넘기면_빠짐없이_한_번씩_나온다() {
        long plannerId = plannerProfileService.onboard(account(), zone).plannerId();
        long guest = guest();
        long late = request(guest, zone, base.plusDays(9));
        long early = request(guest, zone, base.plusDays(5));
        long middle = request(guest, zone, base.plusDays(7));

        List<String> byDeadline = all(plannerId, "deadline");
        assertThat(byDeadline).doesNotHaveDuplicates();
        assertThat(byDeadline.indexOf(id(early))).isLessThan(byDeadline.indexOf(id(middle)));
        assertThat(byDeadline.indexOf(id(middle))).isLessThan(byDeadline.indexOf(id(late)));

        List<String> byLatest = all(plannerId, "latest");
        assertThat(byLatest).doesNotHaveDuplicates().hasSameSizeAs(byDeadline);
        assertThat(byLatest.indexOf(id(middle))).isLessThan(byLatest.indexOf(id(early)));
        assertThat(byLatest.indexOf(id(early))).isLessThan(byLatest.indexOf(id(late)));
    }

    @Test
    void 마감까지_48시간_이하면_마감_임박이다() {
        long plannerId = plannerProfileService.onboard(account(), zone).plannerId();
        long soon = request(guest(), zone, base);
        long later = request(guest(), zone, base);
        LocalDateTime now = LocalDateTime.now(TimeConfig.BUSINESS_ZONE);
        jdbcTemplate.update("update trip_requests set auto_close_at = ? where id = ?", asStored(now.plusHours(47)), soon);
        jdbcTemplate.update("update trip_requests set auto_close_at = ? where id = ?", asStored(now.plusHours(49)), later);

        FeedSummaryResponse feed = feedService.feed(plannerId, "deadline", false, null, 100);

        assertThat(find(feed, soon).urgent()).isTrue();
        assertThat(find(feed, later).urgent()).isFalse();
    }

    /** JPA는 서울 시각을 JVM 시간대 시각으로 보고 저장하므로, JdbcTemplate으로 넣을 때도 같은 변환을 한다(CI는 UTC). */
    static LocalDateTime asStored(LocalDateTime time) {
        return time.atZone(ZoneId.systemDefault()).withZoneSameInstant(TimeConfig.BUSINESS_ZONE).toLocalDateTime();
    }

    @Test
    void API는_ID를_문자열로_마감을_오프셋_시각으로_주고_잘못된_정렬_limit_cursor는_400이다() throws Exception {
        long plannerAccount = account();
        plannerProfileService.onboard(plannerAccount, zone);
        request(guest(), zone, base);
        request(guest(), zone, base.plusDays(1));

        JsonNode page = json(mockMvc.perform(get("/api/planner/me/feed").param("limit", "1")
                        .with(login(plannerAccount)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.nextCursor").isString())
                .andReturn().getResponse().getContentAsString());
        JsonNode first = page.get("items").get(0);
        assertThat(first.get("id").isString()).isTrue();
        assertThat(first.get("deadline").asString()).endsWith("+09:00");
        assertThat(page.has("openCount")).isTrue();

        mockMvc.perform(get("/api/planner/me/feed").param("sort", "views").with(login(plannerAccount)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        mockMvc.perform(get("/api/planner/me/feed").param("limit", "0").with(login(plannerAccount)))
                .andExpect(status().isBadRequest());
        // 다른 정렬에서 받은 cursor는 못 쓴다.
        mockMvc.perform(get("/api/planner/me/feed").param("sort", "latest")
                        .param("cursor", page.get("nextCursor").asString()).with(login(plannerAccount)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CURSOR"));
    }

    private List<String> all(long plannerId, String sort) {
        List<String> ids = new ArrayList<>();
        String cursor = null;
        do {
            FeedSummaryResponse page = feedService.feed(plannerId, sort, false, cursor, 2);
            assertThat(page.items()).hasSizeLessThanOrEqualTo(2);
            ids.addAll(ids(page.items()));
            cursor = page.nextCursor();
        } while (cursor != null);
        return ids;
    }

    private long account() {
        return accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, "feed-" + UUID.randomUUID());
    }

    private long guest() {
        String providerId = "feed-guest-" + UUID.randomUUID();
        guestFixture.guestProfile(providerId);
        return accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, providerId);
    }

    private long request(long guestAccountId, long regionId, LocalDate start) {
        return tripRequestCommandService.create(guestAccountId, new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(regionId), start, start.plusDays(1))),
                1, 1, List.of("먹거리", "힐링"), 200_000, List.of("렌터카"), "조용한 곳 좋아해요.", List.of(), null));
    }

    private long proposal(long plannerId, long tripRequestId, long regionId, String status) {
        long rowId = jdbcTemplate.queryForObject(
                "select id from trip_request_regions where trip_request_id = ? and region_id = ?", Long.class,
                tripRequestId, regionId);
        LocalDateTime now = LocalDateTime.now(TimeConfig.BUSINESS_ZONE);
        LocalDateTime submittedAt = "DRAFT".equals(status) ? null : now;
        jdbcTemplate.update("""
                insert into proposals (planner_id, trip_request_id, trip_request_region_id, region_id, status,
                    full_price, draft_content, first_submitted_at, submitted_at, created_at, updated_at)
                values (?, ?, ?, ?, ?, 0, '{"fullPrice":0,"days":[]}', ?, ?, ?, ?)
                """, plannerId, tripRequestId, rowId, regionId, status, submittedAt, submittedAt, now, now);
        return jdbcTemplate.queryForObject(
                "select id from proposals where trip_request_region_id = ? and planner_id = ?", Long.class,
                rowId, plannerId);
    }

    private JsonNode json(String body) {
        return objectMapper.readTree(body);
    }

    private static FeedItemResponse find(FeedSummaryResponse feed, long tripRequestId) {
        return feed.items().stream().filter(item -> item.id().equals(id(tripRequestId))).findFirst().orElseThrow();
    }

    private static List<String> ids(List<FeedItemResponse> items) {
        return items.stream().map(FeedItemResponse::id).toList();
    }

    private static String id(long value) {
        return String.valueOf(value);
    }

    private static RequestPostProcessor login(long accountId) {
        LoginUser loginUser = new LoginUser(accountId, AuthProvider.GOOGLE);
        return authentication(new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities()));
    }
}
