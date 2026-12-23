package com.dearhyunji.guest.triprequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.triprequest.service.port.TripRequestProposalPort;
import com.dearhyunji.support.GuestFixture;
import com.jayway.jsonpath.JsonPath;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class TripRequestReviseFlowTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @MockitoBean
    TripRequestProposalPort proposalPort;

    private List<Long> zoneIds;
    private LocalDate base;

    @BeforeEach
    void setUp() {
        zoneIds = jdbcTemplate.queryForList(
                "select id from regions where type = 'TRAVEL_ZONE' and active = true order by id limit 2", Long.class);
        base = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(30);
    }

    @Test
    void 제안_없는_의뢰서는_권역_순서와_목적_순위를_바꿔_고칠_수_있다() throws Exception {
        MockHttpSession owner = loginWithSetup("revise-owner");
        long id = create(owner, body(zoneIds.get(0), zoneIds.get(1), "[\"먹거리\",\"힐링\"]", null));

        String swapped = body(zoneIds.get(1), zoneIds.get(0), "[\"힐링\",\"먹거리\"]", null)
                .replace("\"women\":1", "\"women\":2");
        mockMvc.perform(withCsrf(put("/api/trip-requests/" + id).session(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(swapped))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regions[0].regionId").value(String.valueOf(zoneIds.get(1))))
                .andExpect(jsonPath("$.regions[1].regionId").value(String.valueOf(zoneIds.get(0))))
                .andExpect(jsonPath("$.purposes[0]").value("힐링"))
                .andExpect(jsonPath("$.women").value(2))
                .andExpect(jsonPath("$.editable").value(true));

        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from trip_request_regions where trip_request_id = ?", Long.class, id)).isEqualTo(2);
        then(proposalPort).should().holdDrafts(id);
        then(proposalPort).should().restoreDrafts(id, List.of());
    }

    @Test
    void 권역과_날짜가_그대로면_현지의_임시저장과_권역_줄을_남긴다() throws Exception {
        MockHttpSession owner = loginWithSetup("revise-keep-drafts");
        long id = create(owner, body(zoneIds.get(0), zoneIds.get(1), "[\"먹거리\"]", null));
        List<Long> before = regionRowIds(id);

        String notesOnly = body(zoneIds.get(0), zoneIds.get(1), "[\"힐링\",\"먹거리\"]", null)
                .replace("\"budgetPerPersonWon\":0", "\"budgetPerPersonWon\":50000,\"notes\":\"아침은 가볍게\"");
        mockMvc.perform(withCsrf(put("/api/trip-requests/" + id).session(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(notesOnly))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notes").value("아침은 가볍게"))
                .andExpect(jsonPath("$.purposes[0]").value("힐링"));

        assertThat(regionRowIds(id)).isEqualTo(before);
        then(proposalPort).should(never()).discardDrafts(anyLong());
        then(proposalPort).should(never()).holdDrafts(anyLong());
    }

    @Test
    void 날짜나_권역이_바뀌면_임시저장을_들고_권역_줄을_새로_만든_뒤_다시_만든다() throws Exception {
        MockHttpSession owner = loginWithSetup("revise-drop-drafts");
        long id = create(owner, body(zoneIds.get(0), null, "[\"먹거리\"]", null));
        List<Long> before = regionRowIds(id);

        String moved = body(zoneIds.get(0), null, "[\"먹거리\"]", null)
                .replace("\"endDate\":\"" + base.plusDays(1) + "\"", "\"endDate\":\"" + base.plusDays(2) + "\"");
        mockMvc.perform(withCsrf(put("/api/trip-requests/" + id).session(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(moved))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regions[0].endDate").value(base.plusDays(2).toString()));
        then(proposalPort).should().holdDrafts(id);
        then(proposalPort).should().restoreDrafts(id, List.of());
        assertThat(regionRowIds(id)).hasSize(1).doesNotContainAnyElementsOf(before);

        mockMvc.perform(withCsrf(put("/api/trip-requests/" + id).session(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(body(zoneIds.get(1), null, "[\"먹거리\"]", null)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.regions[0].regionId").value(String.valueOf(zoneIds.get(1))));
        then(proposalPort).should(times(2)).holdDrafts(id);
        then(proposalPort).should(times(2)).restoreDrafts(id, List.of());
    }

    @Test
    void 마감_시각이_지났으면_배치_전이라도_editable_false이고_수정은_409() throws Exception {
        MockHttpSession owner = loginWithSetup("revise-due");
        long id = create(owner, body(zoneIds.get(0), null, "[\"먹거리\"]", null));
        LocalDateTime past = LocalDateTime.now(TimeConfig.BUSINESS_ZONE).minusMinutes(1);
        jdbcTemplate.update("update trip_requests set auto_close_at = ? where id = ?", TripRequestStatusBatchTest.asStored(past), id);

        mockMvc.perform(get("/api/trip-requests/" + id).session(owner))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andExpect(jsonPath("$.editable").value(false));
        mockMvc.perform(withCsrf(put("/api/trip-requests/" + id).session(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(body(zoneIds.get(1), null, "[\"힐링\"]", null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REQUEST_CLOSED"));
    }

    @Test
    void 빈_sourceTripRequestId는_없는_것과_같다() throws Exception {
        MockHttpSession owner = loginWithSetup("copy-blank");
        long id = create(owner, body(zoneIds.get(0), null, "[\"먹거리\"]", ""));

        assertThat(sourceOf(id)).isNull();
    }

    @Test
    void 제안을_받은_의뢰서는_수정_삭제가_409_REQUEST_LOCKED() throws Exception {
        MockHttpSession owner = loginWithSetup("revise-locked");
        long id = create(owner, body(zoneIds.get(0), null, "[\"먹거리\"]", null));
        given(proposalPort.countSubmitted(anyLong())).willReturn(1L);

        mockMvc.perform(get("/api/trip-requests/" + id).session(owner))
                .andExpect(jsonPath("$.proposalCount").value(1))
                .andExpect(jsonPath("$.editable").value(false));
        mockMvc.perform(withCsrf(put("/api/trip-requests/" + id).session(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(body(zoneIds.get(1), null, "[\"힐링\"]", null)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REQUEST_LOCKED"));
        mockMvc.perform(withCsrf(delete("/api/trip-requests/" + id).session(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REQUEST_LOCKED"));
    }

    @Test
    void 마감된_의뢰서는_409_REQUEST_CLOSED_남의_의뢰서는_403() throws Exception {
        MockHttpSession owner = loginWithSetup("revise-closed");
        MockHttpSession other = loginWithSetup("revise-other");
        long id = create(owner, body(zoneIds.get(0), null, "[\"먹거리\"]", null));
        String input = body(zoneIds.get(1), null, "[\"힐링\"]", null);

        mockMvc.perform(withCsrf(put("/api/trip-requests/" + id).session(other))
                        .contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(delete("/api/trip-requests/" + id).session(other)))
                .andExpect(status().isForbidden());

        mockMvc.perform(withCsrf(post("/api/trip-requests/" + id + "/close").session(owner)))
                .andExpect(status().isOk());
        mockMvc.perform(withCsrf(put("/api/trip-requests/" + id).session(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(input))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REQUEST_CLOSED"));
    }

    @Test
    void 잘못된_입력이면_400이고_기존_내용은_그대로() throws Exception {
        MockHttpSession owner = loginWithSetup("revise-invalid");
        long id = create(owner, body(zoneIds.get(0), null, "[\"먹거리\"]", null));

        mockMvc.perform(withCsrf(put("/api/trip-requests/" + id).session(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(body(zoneIds.get(1), null, "[]", null)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NO_PURPOSE"));
        String allExcluded = body(zoneIds.get(1), null, "[\"먹거리\"]", null)
                .replaceFirst("\\}$", ",\"excludedTransports\":[\"대중교통\",\"비행기\",\"배\",\"자차\","
                        + "\"렌터카\",\"택시\",\"도보\",\"자전거\"]}");
        mockMvc.perform(withCsrf(put("/api/trip-requests/" + id).session(owner))
                        .contentType(MediaType.APPLICATION_JSON).content(allExcluded))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ALL_TRANSPORTS_EXCLUDED"));
        mockMvc.perform(get("/api/trip-requests/" + id).session(owner))
                .andExpect(jsonPath("$.regions[0].regionId").value(String.valueOf(zoneIds.get(0))))
                .andExpect(jsonPath("$.purposes[0]").value("먹거리"));
    }

    @Test
    void 마감된_내_의뢰서로_새로_쓰면_원본이_기록되고_남의_것은_403_없는_것은_404() throws Exception {
        MockHttpSession owner = loginWithSetup("copy-owner");
        MockHttpSession other = loginWithSetup("copy-other");
        long source = create(owner, body(zoneIds.get(0), null, "[\"먹거리\"]", null));
        mockMvc.perform(withCsrf(post("/api/trip-requests/" + source + "/close").session(owner)))
                .andExpect(status().isOk());

        long copy = create(owner, body(zoneIds.get(0), null, "[\"먹거리\"]", String.valueOf(source)));
        assertThat(sourceOf(copy)).isEqualTo(source);

        mockMvc.perform(withCsrf(post("/api/trip-requests").session(other))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(zoneIds.get(0), null, "[\"먹거리\"]", String.valueOf(source))))
                .andExpect(status().isForbidden());
        mockMvc.perform(withCsrf(post("/api/trip-requests").session(owner))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(zoneIds.get(0), null, "[\"먹거리\"]", "999999999")))
                .andExpect(status().isNotFound());
    }

    @Test
    void 삭제하면_권역_목적_줄까지_지우고_복사본의_원본_연결은_끊는다() throws Exception {
        MockHttpSession owner = loginWithSetup("delete-owner");
        long source = create(owner, body(zoneIds.get(0), zoneIds.get(1), "[\"먹거리\",\"힐링\"]", null));
        long copy = create(owner, body(zoneIds.get(0), null, "[\"먹거리\"]", String.valueOf(source)));

        mockMvc.perform(withCsrf(delete("/api/trip-requests/" + source).session(owner)))
                .andExpect(status().isNoContent());
        then(proposalPort).should().discardDrafts(source);

        mockMvc.perform(get("/api/trip-requests/" + source).session(owner))
                .andExpect(status().isNotFound());
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from trip_request_regions where trip_request_id = ?", Long.class, source)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from trip_request_purposes where trip_request_id = ?", Long.class, source)).isZero();
        assertThat(sourceOf(copy)).isNull();
    }

    private List<Long> regionRowIds(long id) {
        return jdbcTemplate.queryForList(
                "select id from trip_request_regions where trip_request_id = ? order by visit_order", Long.class, id);
    }

    private Long sourceOf(long id) {
        return jdbcTemplate.queryForObject(
                "select source_trip_request_id from trip_requests where id = ?", Long.class, id);
    }

    private String body(Long firstZone, Long secondZone, String purposes, String sourceId) {
        String regions = "{\"regionId\":\"" + firstZone + "\",\"startDate\":\"" + base + "\",\"endDate\":\""
                + base.plusDays(1) + "\"}";
        if (secondZone != null) {
            regions += ",{\"regionId\":\"" + secondZone + "\",\"startDate\":\"" + base.plusDays(1)
                    + "\",\"endDate\":\"" + base.plusDays(3) + "\"}";
        }
        String source = sourceId == null ? "" : ",\"sourceTripRequestId\":\"" + sourceId + "\"";
        return "{\"regions\":[" + regions + "],\"women\":1,\"men\":0,\"purposes\":" + purposes
                + ",\"budgetPerPersonWon\":0" + source + "}";
    }

    private long create(MockHttpSession session, String body) throws Exception {
        String response = mockMvc.perform(withCsrf(post("/api/trip-requests").session(session))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(JsonPath.read(response, "$.id"));
    }

    private MockHttpSession loginWithSetup(String user) throws Exception {
        MockHttpSession session = (MockHttpSession) mockMvc.perform(
                        withCsrf(post("/api/auth/naver/mock-login").param("user", user)))
                .andExpect(status().isNoContent())
                .andReturn().getRequest().getSession(false);
        mockMvc.perform(withCsrf(post("/api/me/setup").session(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"수정유빈\",\"regionId\":\"" + guestFixture.travelZoneId()
                                + "\",\"ageOver14\":true,\"serviceTerms\":true,\"privacyPolicy\":true}"))
                .andExpect(status().isOk());
        return session;
    }

    private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
        Cookie csrfCookie = mockMvc.perform(get("/api/csrf")).andReturn().getResponse().getCookie("XSRF-TOKEN");
        return request.cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue());
    }
}
