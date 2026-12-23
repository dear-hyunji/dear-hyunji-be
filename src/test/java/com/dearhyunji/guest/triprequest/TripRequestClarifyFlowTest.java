package com.dearhyunji.guest.triprequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.Optional;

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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.dearhyunji.common.llm.LlmClient;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.triprequest.service.port.TripClarificationView;
import com.dearhyunji.guest.triprequest.service.port.TripRequestReader;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class TripRequestClarifyFlowTest {

    private static final String NOTES = "매운 거 잘 못 먹어요.   조용한 곳이면 좋겠어요. 연락은 010-1234-5678로 주세요.";

    @Autowired
    MockMvc mockMvc;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    TripRequestReader tripRequestReader;

    @MockitoBean
    LlmClient llmClient;

    private long zoneId;
    private LocalDate base;

    @BeforeEach
    void setUp() {
        zoneId = jdbcTemplate.queryForObject(
                "select min(id) from regions where type = 'TRAVEL_ZONE' and active = true", Long.class);
        base = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(10);
    }

    @Test
    void 메모에_있는_애매한_표현만_질문으로_돌려주고_연락처는_가려서_보낸다() throws Exception {
        MockHttpSession session = loginWithSetup("clarify-ok");
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of("""
                {"questions":[
                  {"quote":"매운 거 잘 못 먹어요","question":"어느 정도인가요?","options":["김치도 부담돼요","신라면 정도는 괜찮아요"," "]},
                  {"quote":"매운 거  잘 못 먹어요","question":"어느 정도인가요?","options":["김치도 부담돼요","신라면 정도는 괜찮아요"]},
                  {"quote":"바다 보이는 곳","question":"없는 표현","options":["가","나"]},
                  {"quote":"조용한 곳이면","question":"얼마나 조용하면 될까요?","options":["대화가 편하면 돼요"]},
                  {"quote":"조용한 곳이면","question":"얼마나 조용하면 될까요?","options":["대화가 편하면 돼요","사람이 거의 없으면 좋겠어요","대화가 편하면 돼요"]},
                  {"quote":"[연락처]","question":"연락처?","options":["가","나"]}
                ]}
                """));

        clarify(session, NOTES)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value("q1"))
                .andExpect(jsonPath("$[0].quote").value("매운 거 잘 못 먹어요"))
                .andExpect(jsonPath("$[0].options.length()").value(2))
                .andExpect(jsonPath("$[1].id").value("q2"))
                .andExpect(jsonPath("$[1].quote").value("조용한 곳이면"))
                .andExpect(jsonPath("$[1].options.length()").value(2));

        verify(llmClient).completeJson(anyString(),
                argThat(data -> data.contains("[연락처]") && !data.contains("010-1234-5678")));
    }

    @Test
    void 뺀_이동수단을_같이_보내면_요청사항과_어긋나는_곳을_묻고_없는_이동수단은_400() throws Exception {
        MockHttpSession session = loginWithSetup("clarify-transport");
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of("""
                {"questions":[{"quote":"택시를 꼭 타고 싶어요","question":"택시를 빼 두셨는데 타실 건가요?",
                  "options":["택시도 탈래요","택시는 안 탈래요"]}]}
                """));

        mockMvc.perform(withCsrf(post("/api/trip-requests/clarify").session(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"택시를 꼭 타고 싶어요\",\"excludedTransports\":[\"택시\",\"배\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].quote").value("택시를 꼭 타고 싶어요"))
                .andExpect(jsonPath("$[0].options[1]").value("택시는 안 탈래요"));
        verify(llmClient).completeJson(anyString(),
                argThat(data -> data.contains("\"excludedTransports\":[\"배\",\"택시\"]")));

        mockMvc.perform(withCsrf(post("/api/trip-requests/clarify").session(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"택시\",\"excludedTransports\":[\"순간이동\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_TRANSPORT"));
    }

    @Test
    void 같은_메모는_10분_동안_다시_부르지_않고_1시간_10번을_넘으면_429() throws Exception {
        MockHttpSession session = loginWithSetup("clarify-limit");
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of("{\"questions\":[]}"));

        clarify(session, "매운 거 잘 못 먹어요").andExpect(status().isOk());
        clarify(session, "매운 거 잘 못 먹어요").andExpect(status().isOk());
        verify(llmClient, times(1)).completeJson(anyString(), anyString());

        for (int i = 2; i <= 10; i++) {
            clarify(session, "조용한 곳 " + i).andExpect(status().isOk());
        }
        clarify(session, "조용한 곳 11")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("TOO_MANY_REQUESTS"));
        // 캐시는 한도를 넘어도 돌려준다.
        clarify(session, "매운 거 잘 못 먹어요").andExpect(status().isOk());
        verify(llmClient, times(10)).completeJson(anyString(), anyString());
    }

    @Test
    void LLM이_실패하거나_메모가_비면_빈_목록이고_설정_전이면_409_로그인_안_하면_401() throws Exception {
        MockHttpSession session = loginWithSetup("clarify-empty");
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.empty());

        clarify(session, "매운 거 잘 못 먹어요").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of("not json"));
        clarify(session, "조용한 곳").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        clarify(session, "   ").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        clarify(session, "가".repeat(1001)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("NOTES_TOO_LONG"));

        clarify(login("clarify-no-setup"), "매운 거").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SETUP_REQUIRED"));
        mockMvc.perform(withCsrf(post("/api/trip-requests/clarify"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"notes\":\"매운 거\"}"))
                .andExpect(status().isUnauthorized());
        verify(llmClient, times(2)).completeJson(anyString(), anyString());
    }

    @Test
    void 고른_답을_저장하고_상세와_플래너용_조회에_보여준다() throws Exception {
        MockHttpSession session = loginWithSetup("clarify-save");
        String clarifications = "[" + answer(" 매운 거   잘 못 먹어요 ", "어느 정도인가요?", "신라면 정도는 괜찮아요") + ","
                + answer("바다 보이는 곳", "메모에 없는 표현", "아무거나") + ","
                + answer("매운 거 잘 못 먹어요", "다시 물은 같은 표현", "김치도 부담돼요") + "]";

        long id = create(session, NOTES, clarifications);

        mockMvc.perform(get("/api/trip-requests/" + id).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clarifications.length()").value(1))
                .andExpect(jsonPath("$.clarifications[0].quote").value("매운 거 잘 못 먹어요"))
                .andExpect(jsonPath("$.clarifications[0].answer").value("신라면 정도는 괜찮아요"))
                .andExpect(jsonPath("$.confirmedConditions[0]").value("매운 거 잘 못 먹어요 → 신라면 정도는 괜찮아요"))
                .andExpect(jsonPath("$.tags.length()").value(0));

        assertThat(tripRequestReader.findForProposal(id, zoneId).orElseThrow().clarifications())
                .containsExactly(new TripClarificationView("매운 거 잘 못 먹어요", "어느 정도인가요?", "신라면 정도는 괜찮아요"));
    }

    @Test
    void 수정하면_답을_통째로_바꾼다() throws Exception {
        MockHttpSession session = loginWithSetup("clarify-revise");
        long id = create(session, NOTES, "[" + answer("매운 거 잘 못 먹어요", "어느 정도인가요?", "김치도 부담돼요") + "]");

        mockMvc.perform(withCsrf(put("/api/trip-requests/" + id).session(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(NOTES, "[" + answer("조용한 곳이면", "얼마나요?", "대화가 편하면 돼요") + "]")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clarifications.length()").value(1))
                .andExpect(jsonPath("$.clarifications[0].quote").value("조용한 곳이면"));

        mockMvc.perform(withCsrf(put("/api/trip-requests/" + id).session(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("바다 보이는 곳", "[" + answer("조용한 곳이면", "얼마나요?", "대화가 편하면 돼요") + "]")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clarifications.length()").value(0));

        mockMvc.perform(withCsrf(put("/api/trip-requests/" + id).session(session))
                        .contentType(MediaType.APPLICATION_JSON).content(body("바다 보이는 곳", "[]")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clarifications.length()").value(0));
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from trip_request_clarifications where trip_request_id = ?", Long.class, id))
                .isZero();
    }

    @Test
    void 답이_비었거나_길거나_4개_이상이면_400() throws Exception {
        MockHttpSession session = loginWithSetup("clarify-invalid");
        String ok = answer("매운 거 잘 못 먹어요", "어느 정도인가요?", "김치도 부담돼요");

        expectInvalid(session, "[" + answer("매운 거 잘 못 먹어요", "어느 정도인가요?", " ") + "]");
        expectInvalid(session, "[" + answer("매운 거 잘 못 먹어요", "어느 정도인가요?", "가".repeat(31)) + "]");
        expectInvalid(session, "[" + answer("매운 거 잘 못 먹어요", "가".repeat(101), "김치도 부담돼요") + "]");
        expectInvalid(session, "[" + answer(null, "어느 정도인가요?", "김치도 부담돼요") + "]");
        expectInvalid(session, "[null]");
        expectInvalid(session, "[" + ok + "," + ok + "," + ok + "," + ok + "]");
    }

    private void expectInvalid(MockHttpSession session, String clarifications) throws Exception {
        mockMvc.perform(withCsrf(post("/api/trip-requests").session(session))
                        .contentType(MediaType.APPLICATION_JSON).content(body(NOTES, clarifications)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CLARIFICATION"));
    }

    private long create(MockHttpSession session, String notes, String clarifications) throws Exception {
        String response = mockMvc.perform(withCsrf(post("/api/trip-requests").session(session))
                        .contentType(MediaType.APPLICATION_JSON).content(body(notes, clarifications)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(response.replaceAll("\\D", ""));
    }

    private String body(String notes, String clarifications) {
        return "{\"regions\":[{\"regionId\":\"" + zoneId + "\",\"startDate\":\"" + base + "\",\"endDate\":\""
                + base.plusDays(1) + "\"}],\"women\":1,\"men\":0,\"purposes\":[\"관광\"],\"budgetPerPersonWon\":0,"
                + "\"excludedTransports\":[],\"notes\":\"" + notes + "\",\"clarifications\":" + clarifications + "}";
    }

    private static String answer(String quote, String question, String answer) {
        return "{\"quote\":" + (quote == null ? "null" : "\"" + quote + "\"") + ",\"question\":\"" + question
                + "\",\"answer\":\"" + answer + "\"}";
    }

    private ResultActions clarify(MockHttpSession session, String notes)
            throws Exception {
        return mockMvc.perform(withCsrf(post("/api/trip-requests/clarify").session(session))
                .contentType(MediaType.APPLICATION_JSON).content("{\"notes\":\"" + notes + "\"}"));
    }

    private MockHttpSession loginWithSetup(String user) throws Exception {
        MockHttpSession session = login(user);
        mockMvc.perform(withCsrf(post("/api/me/setup").session(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"되묻기유빈\",\"regionId\":\"" + guestFixture.travelZoneId()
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
