package com.dearhyunji.guest.triprequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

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
import com.dearhyunji.guest.triprequest.repository.TripRequestRepository;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class TripRequestCreateFlowTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    TripRequestRepository tripRequestRepository;

    private List<Long> zoneIds;
    private LocalDate base;

    @BeforeEach
    void setUp() {
        zoneIds = jdbcTemplate.queryForList(
                "select id from regions where type = 'TRAVEL_ZONE' and active = true order by id limit 4", Long.class);
        base = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(10);
    }

    @Test
    void 권역_두_개짜리_의뢰서를_저장한다() throws Exception {
        MockHttpSession session = loginWithSetup("req-ok");
        // 일부러 늦은 권역을 먼저 보낸다 → visit_order는 날짜순으로 매겨져야 한다.
        String body = body(
                zone(zoneIds.get(1), base.plusDays(4), base.plusDays(5)) + ","
                        + zone(zoneIds.get(0), base, base.plusDays(2)),
                1, 1, "[\"먹거리\",\"힐링\"]", 350000, "[\"렌터카\",\"렌터카\"]", "  바다 보이는 곳  ");

        String response = mockMvc.perform(withCsrf(post("/api/trip-requests").session(session))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isString())
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(response.replaceAll("\\D", ""));

        Map<String, Object> row = jdbcTemplate.queryForMap("select * from trip_requests where id = ?", id);
        assertThat(row.get("start_date").toString()).isEqualTo(base.toString());
        assertThat(row.get("end_date").toString()).isEqualTo(base.plusDays(5).toString());
        assertThat(row.get("status")).isEqualTo("OPEN");
        assertThat(row.get("notes")).isEqualTo("바다 보이는 곳");
        // DATETIME은 JPA로 읽는다: hibernate.jdbc.time_zone 변환을 거쳐야 JVM 시간대와 상관없이 같은 값.
        assertThat(tripRequestRepository.findById(id).orElseThrow().getAutoCloseAt())
                .isEqualTo(base.plusDays(5).atTime(23, 59));

        assertThat(jdbcTemplate.queryForList(
                "select region_id from trip_request_regions where trip_request_id = ? order by visit_order",
                Long.class, id)).containsExactly(zoneIds.get(0), zoneIds.get(1));
        assertThat(jdbcTemplate.queryForList(
                "select purpose from trip_request_purposes where trip_request_id = ? order by priority",
                String.class, id)).containsExactly("FOOD", "HEALING");
        assertThat(jdbcTemplate.queryForList(
                "select transport from trip_request_excluded_transports where trip_request_id = ?",
                String.class, id)).containsExactly("RENTAL_CAR");
    }

    @Test
    void 권역_입력_규칙을_어기면_400() throws Exception {
        MockHttpSession session = loginWithSetup("req-zone");
        String ok = "[\"관광\"]";

        expectError(session, body("", 1, 0, ok, 0, "[]", ""), "REGION_REQUIRED");
        expectError(session, body(zone(null, base, base), 1, 0, ok, 0, "[]", ""), "REGION_REQUIRED");
        // 배열 안에 null만 와도 500이 아니라 400.
        expectError(session, body("null", 1, 0, ok, 0, "[]", ""), "REGION_REQUIRED");
        expectError(session, body(
                zone(zoneIds.get(0), base, base) + "," + zone(zoneIds.get(1), base.plusDays(1), base.plusDays(1)) + ","
                        + zone(zoneIds.get(2), base.plusDays(2), base.plusDays(2)) + ","
                        + zone(zoneIds.get(3), base.plusDays(3), base.plusDays(3)),
                1, 0, ok, 0, "[]", ""), "TOO_MANY_REGIONS");
        expectError(session, body(
                zone(zoneIds.get(0), base, base) + "," + zone(zoneIds.get(0), base.plusDays(2), base.plusDays(2)),
                1, 0, ok, 0, "[]", ""), "DUPLICATE_REGION");
        expectError(session, body(zone(guestFixture.regionGroupId(), base, base), 1, 0, ok, 0, "[]", ""),
                "REGION_INVALID");
        expectError(session, body(zone(Long.MAX_VALUE, base, base), 1, 0, ok, 0, "[]", ""),
                "REGION_INVALID");
        expectError(session, body(zone(zoneIds.get(0), base.plusDays(2), base), 1, 0, ok, 0, "[]", ""),
                "INVALID_DATES");
        expectError(session, body(
                zone(zoneIds.get(0), base, base.plusDays(3)) + "," + zone(zoneIds.get(1), base.plusDays(2), base.plusDays(4)),
                1, 0, ok, 0, "[]", ""), "OVERLAPPING_REGION_DATES");
    }

    @Test
    void 이동하는_날은_두_권역이_같이_써도_된다() throws Exception {
        MockHttpSession session = loginWithSetup("req-move-day");

        long id = create(session, body(
                zone(zoneIds.get(0), base, base.plusDays(2)) + "," + zone(zoneIds.get(1), base.plusDays(2), base.plusDays(4)),
                1, 0, "[\"관광\"]", 0, "[]", ""));

        assertThat(jdbcTemplate.queryForList(
                "select region_id from trip_request_regions where trip_request_id = ? order by visit_order",
                Long.class, id)).containsExactly(zoneIds.get(0), zoneIds.get(1));
    }

    @Test
    void 지난_날짜는_400_오늘_출발은_되고_마감은_여행_마지막_날_23시59분() throws Exception {
        MockHttpSession session = loginWithSetup("req-dates");
        LocalDate today = LocalDate.now(TimeConfig.BUSINESS_ZONE);

        expectError(session, body(zone(zoneIds.get(0), today.minusDays(1), today.plusDays(1)), 1, 0, "[\"관광\"]", 0, "[]", ""),
                "PAST_DATE");

        // 오늘 출발도 여행 마지막 날 23:59까지 제안을 받는다.
        long todayId = create(session, body(zone(zoneIds.get(0), today, today.plusDays(2)), 1, 0, "[\"관광\"]", 0, "[]", ""));
        assertThat(tripRequestRepository.findById(todayId).orElseThrow().getAutoCloseAt())
                .isEqualTo(today.plusDays(2).atTime(23, 59));
    }

    @Test
    void 인원_목적_경비_요청사항_규칙을_어기면_400() throws Exception {
        MockHttpSession session = loginWithSetup("req-fields");
        String z = zone(zoneIds.get(0), base, base);
        int before = countRequests();

        expectError(session, body(z, 0, 0, "[\"관광\"]", 0, "[]", ""), "NO_PEOPLE");
        expectError(session, body(z, -1, 2, "[\"관광\"]", 0, "[]", ""), "BAD_REQUEST");
        expectError(session, body(z, 1, 0, "[]", 0, "[]", ""), "NO_PURPOSE");
        expectError(session, body(z, 1, 0, "[\"캠핑\"]", 0, "[]", ""), "INVALID_PURPOSE");
        expectError(session, body(z, 1, 0, "[\"관광\",\"관광\"]", 0, "[]", ""), "INVALID_PURPOSE");
        expectError(session, body(z, 1, 0, "[null]", 0, "[]", ""), "INVALID_PURPOSE");
        expectError(session, body(z, 1, 0, "[\"관광\"]", 0, "[null]", ""), "INVALID_TRANSPORT");
        expectError(session, body(z, 1, 0, "[\"관광\"]", -1, "[]", ""), "INVALID_BUDGET");
        expectError(session, body(z, 1, 0, "[\"관광\"]", 10_000_001, "[]", ""), "INVALID_BUDGET");
        // 경비는 원 단위 정수만. 소수는 잘라 받지 않고, int를 넘는 값도 400.
        expectError(session, body(z, 1, 0, "[\"관광\"]", 0, "[]", "").replace("\"budgetPerPersonWon\":0", "\"budgetPerPersonWon\":12000.5"), "BAD_REQUEST");
        expectError(session, body(z, 1, 0, "[\"관광\"]", 0, "[]", "").replace("\"budgetPerPersonWon\":0", "\"budgetPerPersonWon\":99999999999"), "BAD_REQUEST");
        expectError(session, body(z, 1, 0, "[\"관광\"]", 0, "[\"순간이동\"]", ""), "INVALID_TRANSPORT");
        expectError(session, body(z, 1, 0, "[\"관광\"]", 0, "[]", "가".repeat(1001)), "NOTES_TOO_LONG");

        assertThat(countRequests()).isEqualTo(before);
    }

    @Test
    void 경비_상한과_여행_기간_6박7일까지는_저장된다() throws Exception {
        MockHttpSession session = loginWithSetup("req-limits");
        create(session, body(zone(zoneIds.get(0), base, base.plusDays(6)), 1, 0, "[\"관광\"]", 10_000_000, "[]", ""));
    }

    @Test
    void 여행_기간이_6박7일을_넘으면_400() throws Exception {
        MockHttpSession session = loginWithSetup("req-too-long");
        int before = countRequests();

        expectError(session, body(zone(zoneIds.get(0), base, base.plusDays(7)), 1, 0, "[\"관광\"]", 0, "[]", ""),
                "TRIP_TOO_LONG");
        // 권역마다 짧아도 첫 권역 시작부터 마지막 권역 끝까지로 센다.
        expectError(session, body(zone(zoneIds.get(0), base, base.plusDays(3)) + ","
                + zone(zoneIds.get(1), base.plusDays(4), base.plusDays(7)), 1, 0, "[\"관광\"]", 0, "[]", ""),
                "TRIP_TOO_LONG");

        assertThat(countRequests()).isEqualTo(before);
    }

    @Test
    void 이동수단은_하나는_남겨야_하고_8개_전부_빼면_400() throws Exception {
        MockHttpSession session = loginWithSetup("req-transport");
        String z = zone(zoneIds.get(0), base, base.plusDays(1));
        int before = countRequests();

        expectError(session, body(z, 1, 0, "[\"관광\"]", 0, "[\"대중교통\",\"비행기\",\"배\",\"자차\",\"렌터카\","
                + "\"택시\",\"도보\",\"자전거\"]", ""), "ALL_TRANSPORTS_EXCLUDED");
        assertThat(countRequests()).isEqualTo(before);

        create(session, body(z, 1, 0, "[\"관광\"]", 0, "[\"대중교통\",\"비행기\",\"배\",\"자차\",\"렌터카\","
                + "\"택시\",\"자전거\"]", ""));
    }

    @Test
    void 첫_정보_설정_전이면_409() throws Exception {
        MockHttpSession session = login("req-no-setup");

        mockMvc.perform(withCsrf(post("/api/trip-requests").session(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(zone(zoneIds.get(0), base, base), 1, 0, "[\"관광\"]", 0, "[]", "")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SETUP_REQUIRED"));
    }

    @Test
    void 로그인_안_하면_401() throws Exception {
        mockMvc.perform(withCsrf(post("/api/trip-requests"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(zone(zoneIds.get(0), base, base), 1, 0, "[\"관광\"]", 0, "[]", "")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
    }

    private long create(MockHttpSession session, String body) throws Exception {
        String response = mockMvc.perform(withCsrf(post("/api/trip-requests").session(session))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(response.replaceAll("\\D", ""));
    }

    private int countRequests() {
        return jdbcTemplate.queryForObject("select count(*) from trip_requests", Integer.class);
    }

    private static String zone(Long regionId, LocalDate start, LocalDate end) {
        String id = regionId == null ? "null" : "\"" + regionId + "\"";
        return "{\"regionId\":" + id + ",\"startDate\":\"" + start + "\",\"endDate\":\"" + end + "\"}";
    }

    private static String body(String zones, int women, int men, String purposes, int budget,
            String excludedTransports, String notes) {
        return "{\"regions\":[" + zones + "],\"women\":" + women + ",\"men\":" + men
                + ",\"purposes\":" + purposes + ",\"budgetPerPersonWon\":" + budget
                + ",\"excludedTransports\":" + excludedTransports + ",\"notes\":\"" + notes + "\"}";
    }

    private void expectError(MockHttpSession session, String body, String code) throws Exception {
        mockMvc.perform(withCsrf(post("/api/trip-requests").session(session))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(code));
    }

    private MockHttpSession loginWithSetup(String user) throws Exception {
        MockHttpSession session = login(user);
        mockMvc.perform(withCsrf(post("/api/me/setup").session(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"의뢰유빈\",\"regionId\":\"" + guestFixture.travelZoneId()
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
