package com.dearhyunji.guest.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class PaymentFlowTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    private List<Long> packageIds;

    @BeforeEach
    void setUp() {
        packageIds = jdbcTemplate.queryForList(
                "select id from charge_packages where active = true order by display_order, id", Long.class);
    }

    @Test
    void 충전_상품은_로그인_없이_표시_순서대로_조회한다() throws Exception {
        mockMvc.perform(get("/api/charge-packages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].id").value(String.valueOf(packageIds.get(0))))
                .andExpect(jsonPath("$[0].stamps").value(30))
                .andExpect(jsonPath("$[0].bonus").value(0))
                .andExpect(jsonPath("$[0].priceWon").value(3000))
                .andExpect(jsonPath("$[2].stamps").value(100))
                .andExpect(jsonPath("$[2].bonus").value(10))
                .andExpect(jsonPath("$[2].priceWon").value(10000));
    }

    @Test
    void 보너스_상품을_결제하면_충전과_보너스를_원장에_같이_남긴다() throws Exception {
        MockHttpSession session = loginWithSetup("pay-ok");
        long packageId = packageIds.get(2);

        String response = pay(session, UUID.randomUUID().toString(), String.valueOf(packageId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentId").isString())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.wallet.paid").value(100))
                .andExpect(jsonPath("$.wallet.bonus").value(10))
                .andReturn().getResponse().getContentAsString();
        long paymentId = paymentId(response);

        assertThat(jdbcTemplate.queryForObject(
                "select status from payments where id = ?", String.class, paymentId)).isEqualTo("CONFIRMED");
        assertThat(jdbcTemplate.queryForObject(
                "select amount_won from payments where id = ?", Long.class, paymentId)).isEqualTo(10000L);
        assertThat(jdbcTemplate.queryForList(
                "select kind from wallet_ledger_entries where payment_id = ? order by id", String.class, paymentId))
                .containsExactly("CHARGE", "BONUS");
    }

    @Test
    void 보너스_없는_상품은_충전_기록만_남긴다() throws Exception {
        MockHttpSession session = loginWithSetup("pay-no-bonus");

        String response = pay(session, UUID.randomUUID().toString(), String.valueOf(packageIds.get(0)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.wallet.paid").value(30))
                .andExpect(jsonPath("$.wallet.bonus").value(0))
                .andReturn().getResponse().getContentAsString();

        assertThat(jdbcTemplate.queryForList(
                "select kind from wallet_ledger_entries where payment_id = ?", String.class, paymentId(response)))
                .containsExactly("CHARGE");
    }

    @Test
    void 같은_키로_10번_보내도_결제와_적립은_한_번만() throws Exception {
        MockHttpSession session = loginWithSetup("pay-replay");
        String key = UUID.randomUUID().toString();
        String packageId = String.valueOf(packageIds.get(1));

        Set<String> paymentIds = new HashSet<>();
        for (int i = 0; i < 10; i++) {
            String response = pay(session, key, packageId)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CONFIRMED"))
                    .andExpect(jsonPath("$.wallet.paid").value(50))
                    .andReturn().getResponse().getContentAsString();
            paymentIds.add(String.valueOf(paymentId(response)));
        }

        assertThat(paymentIds).hasSize(1);
        long paymentId = Long.parseLong(paymentIds.iterator().next());
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from payments where idempotency_key = ?", Integer.class, key)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from wallet_ledger_entries where payment_id = ?", Integer.class, paymentId))
                .isEqualTo(1);
    }

    @Test
    void 같은_키에_다른_상품을_보내면_409() throws Exception {
        MockHttpSession session = loginWithSetup("pay-reused");
        String key = UUID.randomUUID().toString();
        pay(session, key, String.valueOf(packageIds.get(0))).andExpect(status().isOk());

        pay(session, key, String.valueOf(packageIds.get(1)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
    }

    @Test
    void 다른_사람이_같은_키를_써도_각자_결제된다() throws Exception {
        String key = UUID.randomUUID().toString();
        String packageId = String.valueOf(packageIds.get(0));

        pay(loginWithSetup("pay-key-a"), key, packageId).andExpect(status().isOk());
        pay(loginWithSetup("pay-key-b"), key, packageId).andExpect(status().isOk());

        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from payments where idempotency_key = ?", Integer.class, key)).isEqualTo(2);
    }

    @Test
    void 중복_방지_키가_없거나_너무_길면_400() throws Exception {
        MockHttpSession session = loginWithSetup("pay-no-key");
        String packageId = String.valueOf(packageIds.get(0));

        expectError(pay(session, null, packageId), 400, "IDEMPOTENCY_KEY_REQUIRED");
        expectError(pay(session, "   ", packageId), 400, "IDEMPOTENCY_KEY_REQUIRED");
        expectError(pay(session, "k".repeat(101), packageId), 400, "IDEMPOTENCY_KEY_REQUIRED");
    }

    @Test
    void 없는_상품이면_400이고_결제를_남기지_않는다() throws Exception {
        MockHttpSession session = loginWithSetup("pay-unknown");
        String key = UUID.randomUUID().toString();

        expectError(pay(session, key, "999999"), 400, "UNKNOWN_PACKAGE");
        expectError(pay(session, UUID.randomUUID().toString(), "abc"), 400, "UNKNOWN_PACKAGE");
        expectError(pay(session, UUID.randomUUID().toString(), null), 400, "UNKNOWN_PACKAGE");

        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from payments where idempotency_key = ?", Integer.class, key)).isZero();
    }

    @Test
    void 판매_중지된_상품은_결제할_수_없다() throws Exception {
        MockHttpSession session = loginWithSetup("pay-inactive");
        jdbcTemplate.update("insert into charge_packages (stamps, bonus_stamps, price_won, active, display_order) "
                + "values (10, 0, 1000, false, 99)");
        long inactiveId = jdbcTemplate.queryForObject(
                "select max(id) from charge_packages where active = false", Long.class);

        expectError(pay(session, UUID.randomUUID().toString(), String.valueOf(inactiveId)), 400, "UNKNOWN_PACKAGE");
        mockMvc.perform(get("/api/charge-packages")).andExpect(jsonPath("$.length()").value(4));
    }

    @Test
    void 최초_설정_전이면_409() throws Exception {
        MockHttpSession session = login("pay-no-setup");

        expectError(pay(session, UUID.randomUUID().toString(), String.valueOf(packageIds.get(0))),
                409, "SETUP_REQUIRED");
    }

    @Test
    void 로그인_안_하면_401() throws Exception {
        mockMvc.perform(withCsrf(post("/api/payments"))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"packageId\":\"" + packageIds.get(0) + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("LOGIN_REQUIRED"));
    }

    private ResultActions pay(MockHttpSession session, String key, String packageId) throws Exception {
        MockHttpServletRequestBuilder request = withCsrf(post("/api/payments").session(session))
                .contentType(MediaType.APPLICATION_JSON)
                .content(packageId == null ? "{\"packageId\":null}" : "{\"packageId\":\"" + packageId + "\"}");
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return mockMvc.perform(request);
    }

    private static void expectError(ResultActions result, int status, String code) throws Exception {
        result.andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code));
    }

    private static long paymentId(String response) {
        return Long.parseLong(response.replaceAll(".*\"paymentId\":\"(\\d+)\".*", "$1"));
    }

    private MockHttpSession loginWithSetup(String user) throws Exception {
        MockHttpSession session = login(user);
        mockMvc.perform(withCsrf(post("/api/me/setup").session(session))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nickname\":\"충전유빈\",\"regionId\":\"" + guestFixture.travelZoneId()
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
