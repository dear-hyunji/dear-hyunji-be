package com.dearhyunji.guest.triprequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.servlet.http.Cookie;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.support.GuestFixture;
import com.jayway.jsonpath.JsonPath;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class TripRequestQueryFlowTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private LocalDate base;

    @BeforeEach
    void setUp() {
        base = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(20);
    }

    @Test
    void 피드는_권역으로_거르고_모집_중을_먼저_최신순으로_보여준다() throws Exception {
        long zone = zoneFromEnd(0);
        long otherZone = zoneFromEnd(1);
        MockHttpSession writer = loginWithSetup("feed-writer");
        long closed = create(writer, zone);
        long older = create(writer, zone);
        long newer = create(writer, zone);
        long traveled = create(writer, zone);
        create(writer, otherZone);
        setStatus(closed, "CLOSED");
        setStatus(traveled, "TRAVELED");

        // 로그인 없이도 볼 수 있다.
        String json = mockMvc.perform(get("/api/trip-requests").param("regionId", String.valueOf(zone))
                        .param("sort", "latest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nextCursor").doesNotExist())
                .andExpect(jsonPath("$.items[0].regions[0].regionId").value(String.valueOf(zone)))
                .andExpect(jsonPath("$.items[0].regions[0].group").isNotEmpty())
                .andExpect(jsonPath("$.items[0].regions[0].travelZone").isNotEmpty())
                .andExpect(jsonPath("$.items[0].purposes[0]").value("먹거리"))
                .andExpect(jsonPath("$.items[0].tags[0]").value("렌터카 안 탐"))
                .andReturn().getResponse().getContentAsString();

        assertThat(ids(json)).containsExactly(newer, older, closed);
    }

    @Test
    void 인기순은_조회수_내림차순이고_cursor로_끝까지_넘긴다() throws Exception {
        long zone = zoneFromEnd(2);
        MockHttpSession writer = loginWithSetup("views-writer");
        long a = create(writer, zone);
        long b = create(writer, zone);
        long c = create(writer, zone);
        long d = create(writer, zone);
        setViews(a, 5);
        setViews(b, 9);
        setViews(c, 5);
        setStatus(d, "CLOSED");
        setViews(d, 100);

        List<Long> seen = new ArrayList<>();
        String cursor = null;
        int pages = 0;
        do {
            MockHttpServletRequestBuilder request = get("/api/trip-requests")
                    .param("regionId", String.valueOf(zone)).param("sort", "views").param("limit", "1");
            if (cursor != null) {
                request.param("cursor", cursor);
            }
            String json = mockMvc.perform(request).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            seen.addAll(ids(json));
            cursor = JsonPath.read(json, "$.nextCursor");
            pages++;
        } while (cursor != null && pages < 10);

        // 마감(d)은 조회수가 커도 모집 중 뒤. 조회수가 같으면 최신 id 먼저.
        assertThat(seen).containsExactly(b, c, a, d);
    }

    @Test
    void 잘못된_cursor_정렬_limit은_400() throws Exception {
        long zone = zoneFromEnd(3);
        MockHttpSession writer = loginWithSetup("cursor-writer");
        create(writer, zone);
        create(writer, zone);
        String json = mockMvc.perform(get("/api/trip-requests").param("regionId", String.valueOf(zone))
                        .param("sort", "latest").param("limit", "1"))
                .andReturn().getResponse().getContentAsString();
        String cursor = JsonPath.read(json, "$.nextCursor");

        // 다른 정렬에서 재사용
        expectFeedError(get("/api/trip-requests").param("regionId", String.valueOf(zone))
                .param("sort", "views").param("cursor", cursor), "INVALID_CURSOR");
        // 다른 권역에서 재사용
        expectFeedError(get("/api/trip-requests").param("regionId", String.valueOf(zoneFromEnd(4)))
                .param("sort", "latest").param("cursor", cursor), "INVALID_CURSOR");
        // 위조
        expectFeedError(get("/api/trip-requests").param("sort", "latest").param("cursor", "x" + cursor),
                "INVALID_CURSOR");
        expectFeedError(get("/api/trip-requests").param("cursor", "garbage"), "INVALID_CURSOR");
        expectFeedError(get("/api/trip-requests").param("sort", "popular"), "BAD_REQUEST");
        expectFeedError(get("/api/trip-requests").param("limit", "0"), "BAD_REQUEST");
        expectFeedError(get("/api/trip-requests").param("limit", "101"), "BAD_REQUEST");
        expectFeedError(get("/api/trip-requests").param("regionId", "abc"), "REGION_INVALID");
    }

    @Test
    void 없는_권역이면_400() throws Exception {
        long missing = jdbcTemplate.queryForObject("select max(id) + 1000 from regions", Long.class);

        expectFeedError(get("/api/trip-requests").param("regionId", String.valueOf(missing)), "REGION_INVALID");
    }

    // 뒤쪽 권역은 다른 테스트가 쓰므로 앞쪽 그룹을 쓴다(H2를 테스트끼리 공유해서).
    @Test
    void 상위_지역으로_거르면_그_아래_여행권역_의뢰서를_모두_보여준다() throws Exception {
        long group = jdbcTemplate.queryForObject("""
                select g.id from regions g join regions z on z.parent_id = g.id
                where g.type = 'REGION_GROUP' and g.active = true and z.active = true
                group by g.id having count(*) >= 2 order by g.id limit 1
                """, Long.class);
        List<Long> zones = jdbcTemplate.queryForList(
                "select id from regions where parent_id = ? and active = true order by id", Long.class, group);
        long outside = jdbcTemplate.queryForObject(
                "select min(id) from regions where type = 'TRAVEL_ZONE' and active = true and parent_id <> ?",
                Long.class, group);
        MockHttpSession writer = loginWithSetup("feed-group");
        long first = create(writer, zones.get(0));
        long second = create(writer, zones.get(1));
        long other = create(writer, outside);

        String json = mockMvc.perform(get("/api/trip-requests").param("regionId", String.valueOf(group))
                        .param("sort", "latest").param("limit", "100"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(ids(json)).contains(second, first).doesNotContain(other);
        List<String> regionIds = JsonPath.read(json, "$.items[*].regions[0].regionId");
        assertThat(regionIds).allMatch(id -> zones.contains(Long.valueOf(id)));
    }

    @Test
    void 상세는_남이_볼_때만_조회수가_오르고_주인만_수정_가능() throws Exception {
        MockHttpSession owner = loginWithSetup("detail-owner");
        MockHttpSession other = loginWithSetup("detail-other");
        long id = create(owner, zoneFromEnd(5));

        mockMvc.perform(get("/api/trip-requests/" + id).session(owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewCount").value(0))
                .andExpect(jsonPath("$.editable").value(true))
                .andExpect(jsonPath("$.notes").value("바다 보이는 곳"))
                .andExpect(jsonPath("$.excludedTransports[0]").value("렌터카"))
                .andExpect(jsonPath("$.autoCloseAt").value(base.plusDays(1) + "T23:59:00+09:00"));

        mockMvc.perform(get("/api/trip-requests/" + id).session(other))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.viewCount").value(1))
                .andExpect(jsonPath("$.editable").value(false));
        mockMvc.perform(get("/api/trip-requests/" + id).session(other))
                .andExpect(jsonPath("$.viewCount").value(2));
        mockMvc.perform(get("/api/trip-requests/" + id).session(owner))
                .andExpect(jsonPath("$.viewCount").value(2));
    }

    @Test
    void 상세_없는_의뢰서는_404_로그인_안_하면_401() throws Exception {
        MockHttpSession viewer = loginWithSetup("detail-404");

        mockMvc.perform(get("/api/trip-requests/999999999").session(viewer))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
        mockMvc.perform(get("/api/trip-requests/abc").session(viewer))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/trip-requests/1"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
    }

    @Test
    void 내_의뢰서는_내_것만_최신순() throws Exception {
        MockHttpSession me = loginWithSetup("mine-me");
        MockHttpSession other = loginWithSetup("mine-other");
        long first = create(me, zoneFromEnd(6));
        create(other, zoneFromEnd(6));
        long second = create(me, zoneFromEnd(7));

        String json = mockMvc.perform(get("/api/me/trip-requests").session(me))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("OPEN"))
                .andExpect(jsonPath("$[0].proposalCount").value(0))
                .andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(json, "$[*].id");
        assertThat(ids).containsExactly(String.valueOf(second), String.valueOf(first));

        mockMvc.perform(get("/api/me/trip-requests").session(login("mine-no-setup")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SETUP_REQUIRED"));
    }

    // 다른 테스트가 앞쪽 권역을 쓰므로 여기서는 뒤쪽 권역을 쓴다(H2를 테스트끼리 공유해서).
    private long zoneFromEnd(int index) {
        return jdbcTemplate.queryForList(
                "select id from regions where type = 'TRAVEL_ZONE' and active = true order by id desc", Long.class)
                .get(index);
    }

    private void setStatus(long id, String status) {
        jdbcTemplate.update("update trip_requests set status = ? where id = ?", status, id);
    }

    private void setViews(long id, long views) {
        jdbcTemplate.update("update trip_requests set view_count = ? where id = ?", views, id);
    }

    private static List<Long> ids(String json) {
        List<String> ids = JsonPath.read(json, "$.items[*].id");
        return ids.stream().map(Long::valueOf).toList();
    }

    private void expectFeedError(MockHttpServletRequestBuilder request, String code) throws Exception {
        mockMvc.perform(request).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(code));
    }

    private long create(MockHttpSession session, long zone) throws Exception {
        String body = "{\"regions\":[{\"regionId\":\"" + zone + "\",\"startDate\":\"" + base + "\",\"endDate\":\""
                + base.plusDays(1) + "\"}],\"women\":1,\"men\":1,\"purposes\":[\"먹거리\",\"힐링\"],"
                + "\"budgetPerPersonWon\":300000,\"excludedTransports\":[\"렌터카\"],\"notes\":\"바다 보이는 곳\"}";
        String response = mockMvc.perform(withCsrf(post("/api/trip-requests").session(session))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(JsonPath.read(response, "$.id"));
    }

    private MockHttpSession loginWithSetup(String user) throws Exception {
        MockHttpSession session = login(user);
        mockMvc.perform(withCsrf(post("/api/me/setup").session(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"조회유빈\",\"regionId\":\"" + guestFixture.travelZoneId()
                                + "\",\"ageOver14\":true,\"serviceTerms\":true,\"privacyPolicy\":true}"))
                .andExpect(status().isOk());
        return session;
    }

    private MockHttpSession login(String user) throws Exception {
        return (MockHttpSession) mockMvc.perform(withCsrf(post("/api/auth/naver/mock-login").param("user", user)))
                .andExpect(status().isNoContent())
                .andReturn()
                .getRequest()
                .getSession(false);
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie csrfCookie = mockMvc.perform(get("/api/csrf"))
                .andReturn()
                .getResponse()
                .getCookie("XSRF-TOKEN");
        return request.cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue());
    }
}
