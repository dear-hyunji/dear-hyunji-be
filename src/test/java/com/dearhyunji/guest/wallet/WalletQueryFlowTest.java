package com.dearhyunji.guest.wallet;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;

import jakarta.servlet.http.Cookie;

import org.hamcrest.Matchers;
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

import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.service.SpendResult;
import com.dearhyunji.guest.wallet.service.WalletLedgerService;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class WalletQueryFlowTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    WalletLedgerService walletLedgerService;

    private List<Long> packageIds;

    @BeforeEach
    void setUp() {
        packageIds = jdbcTemplate.queryForList(
                "select id from charge_packages where active = true order by display_order, id", Long.class);
    }

    @Test
    void 처음_설정한_여행자는_잔액_0과_빈_내역을_받는다() throws Exception {
        MockHttpSession session = loginWithSetup("wallet-empty", "빈지갑");

        mockMvc.perform(get("/api/me/wallet").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paid").value(0))
                .andExpect(jsonPath("$.bonus").value(0));
        mockMvc.perform(get("/api/me/ledger").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
    }

    @Test
    void 충전_내역은_최신순으로_cursor를_따라_끝까지_읽는다() throws Exception {
        MockHttpSession session = loginWithSetup("wallet-charge", "충전내역");
        pay(session, packageIds.get(0));
        pay(session, packageIds.get(2));

        mockMvc.perform(get("/api/me/wallet").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paid").value(130))
                .andExpect(jsonPath("$.bonus").value(10));

        String first = mockMvc.perform(get("/api/me/ledger").param("limit", "2").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].kind").value("BONUS"))
                .andExpect(jsonPath("$.items[0].title").value("보너스 적립"))
                .andExpect(jsonPath("$.items[0].detail").value("충전 보너스"))
                .andExpect(jsonPath("$.items[0].amount").value(10))
                .andExpect(jsonPath("$.items[0].id").isString())
                .andExpect(jsonPath("$.items[0].at").value(Matchers.endsWith("+09:00")))
                .andExpect(jsonPath("$.items[1].kind").value("CHARGE"))
                .andExpect(jsonPath("$.items[1].detail").value("결제 10,000원"))
                .andExpect(jsonPath("$.items[1].amount").value(100))
                .andExpect(jsonPath("$.nextCursor").isString())
                .andReturn().getResponse().getContentAsString();

        mockMvc.perform(get("/api/me/ledger").param("limit", "2").param("cursor", nextCursor(first))
                        .session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].kind").value("CHARGE"))
                .andExpect(jsonPath("$.items[0].title").value("충전"))
                .andExpect(jsonPath("$.items[0].detail").value("결제 3,000원"))
                .andExpect(jsonPath("$.items[0].amount").value(30))
                .andExpect(jsonPath("$.nextCursor").doesNotExist());
    }

    @Test
    void 열람은_음수로_되돌림은_원래_거래_이름과_양수로_보여준다() throws Exception {
        MockHttpSession session = loginWithSetup("wallet-spend", "열람내역");
        pay(session, packageIds.get(0));
        long profileId = profileId("열람내역");
        SpendResult spent = walletLedgerService.spend(profileId, LedgerKind.UNLOCK_ALL, 20, null);
        walletLedgerService.reverse(profileId, spent.ledgerEntryId());

        mockMvc.perform(get("/api/me/ledger").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].kind").value("REVERSAL"))
                .andExpect(jsonPath("$.items[0].title").value("되돌림"))
                .andExpect(jsonPath("$.items[0].detail").value("제안서 전체 열기 취소"))
                .andExpect(jsonPath("$.items[0].amount").value(20))
                .andExpect(jsonPath("$.items[1].kind").value("UNLOCK_ALL"))
                .andExpect(jsonPath("$.items[1].title").value("제안서 전체 열기"))
                .andExpect(jsonPath("$.items[1].amount").value(-20));
    }

    @Test
    void 남의_cursor나_고친_cursor는_400이다() throws Exception {
        MockHttpSession owner = loginWithSetup("wallet-owner", "커서주인");
        pay(owner, packageIds.get(2));
        String first = mockMvc.perform(get("/api/me/ledger").param("limit", "1").session(owner))
                .andReturn().getResponse().getContentAsString();
        String cursor = nextCursor(first);

        MockHttpSession other = loginWithSetup("wallet-other", "커서남");
        mockMvc.perform(get("/api/me/ledger").param("cursor", cursor).session(other))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CURSOR"));
        mockMvc.perform(get("/api/me/ledger").param("cursor", cursor + "x").session(owner))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CURSOR"));
    }

    @Test
    void limit_범위_밖은_400이다() throws Exception {
        MockHttpSession session = loginWithSetup("wallet-limit", "리밋");
        mockMvc.perform(get("/api/me/ledger").param("limit", "0").session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        mockMvc.perform(get("/api/me/ledger").param("limit", "101").session(session))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
    }

    @Test
    void 설정_전이면_409_로그인_안_했으면_401이다() throws Exception {
        MockHttpSession session = login("wallet-no-setup");
        mockMvc.perform(get("/api/me/wallet").session(session))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SETUP_REQUIRED"));
        mockMvc.perform(get("/api/me/ledger").session(session))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SETUP_REQUIRED"));
        mockMvc.perform(get("/api/me/wallet"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
    }

    private void pay(MockHttpSession session, long packageId) throws Exception {
        mockMvc.perform(withCsrf(post("/api/payments").session(session))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageId\":\"" + packageId + "\"}"))
                .andExpect(status().isOk());
    }

    private long profileId(String nickname) {
        return jdbcTemplate.queryForObject("select id from guest_profiles where nickname = ?", Long.class, nickname);
    }

    private static String nextCursor(String response) {
        return response.replaceAll(".*\"nextCursor\":\"([^\"]+)\".*", "$1");
    }

    private MockHttpSession loginWithSetup(String user, String nickname) throws Exception {
        MockHttpSession session = login(user);
        mockMvc.perform(withCsrf(post("/api/me/setup").session(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"" + nickname + "\",\"regionId\":\"" + guestFixture.travelZoneId()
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
