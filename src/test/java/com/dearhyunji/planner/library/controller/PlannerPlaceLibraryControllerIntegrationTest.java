package com.dearhyunji.planner.library.controller;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.guest.profile.dto.SetupRequest;
import com.dearhyunji.guest.profile.service.GuestSetupService;
import com.dearhyunji.planner.library.client.KakaoLocalClient;
import com.dearhyunji.planner.library.client.KakaoPlaceSearchResult;
import com.dearhyunji.planner.library.client.KakaoPlaceSnapshot;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.profile.service.PlannerProfileService;
import com.dearhyunji.region.dto.RegionOptionResponse;
import com.dearhyunji.region.service.RegionQueryService;

import static org.hamcrest.Matchers.endsWith;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ActiveProfiles("test")
@SpringBootTest
@AutoConfigureMockMvc
class PlannerPlaceLibraryControllerIntegrationTest {

    @Autowired
    MockMvc mockMvc;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    GuestSetupService guestSetupService;

    @Autowired
    PlannerProfileService plannerProfileService;

    @Autowired
    RegionQueryService regionQueryService;

    @MockitoBean
    KakaoLocalClient kakaoLocalClient;

    @Test
    void searchesWithSignedTokenAndManagesTheLibraryLifecycle() throws Exception {
        long accountId = onboardedAccount();
        KakaoPlaceSnapshot place = place("kakao-101");
        when(kakaoLocalClient.search("강릉 카페", 1, 15))
                .thenReturn(new KakaoPlaceSearchResult(List.of(place), 1, true));

        String searchBody = mockMvc.perform(get("/api/planner/places/search")
                        .with(login(accountId)).param("q", "강릉 카페"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].kakaoId").value("kakao-101"))
                .andExpect(jsonPath("$.items[0].category").value("카페"))
                .andExpect(jsonPath("$.items[0].area").value("강릉시 견소동"))
                .andExpect(jsonPath("$.items[0].addressName").value("강원 강릉시 견소동 1"))
                .andExpect(jsonPath("$.items[0].placeToken").isNotEmpty())
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.isEnd").value(true))
                .andReturn().getResponse().getContentAsString();
        String placeToken = JsonPath.read(searchBody, "$.items[0].placeToken");
        verify(kakaoLocalClient).search("강릉 카페", 1, 15);

        String createdBody = mockMvc.perform(post("/api/planner/me/library-places")
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"placeToken":"%s","memo":"창가 추천","closedDays":["TUESDAY"],
                                 "operatingInfoConfirmed":true}
                                """.formatted(placeToken)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kakaoId").value("kakao-101"))
                .andExpect(jsonPath("$.memo").value("창가 추천"))
                .andExpect(jsonPath("$.closedDays[0]").value("TUESDAY"))
                .andExpect(jsonPath("$.closedDaysSource").value("PLANNER_CONFIRMED"))
                .andExpect(jsonPath("$.verificationStatus").value("KAKAO_ONLY"))
                .andExpect(jsonPath("$.area").value("강릉시 견소동"))
                .andExpect(jsonPath("$.version").isNumber())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(createdBody, "$.id");
        long createdVersion = ((Number) JsonPath.read(createdBody, "$.version")).longValue();

        mockMvc.perform(get("/api/planner/me/library-places")
                        .with(login(accountId)).param("category", "카페").param("status", "OPEN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCount").value(1))
                .andExpect(jsonPath("$.capacity").value(300))
                .andExpect(jsonPath("$.items[0].id").value(id));

        String updatedBody = mockMvc.perform(patch("/api/planner/me/library-places/{id}", id)
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"memo":"휴무 없음 확인","closedDays":[],"operatingInfoConfirmed":true,"version":%d}
                                """.formatted(createdVersion)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.memo").value("휴무 없음 확인"))
                .andExpect(jsonPath("$.closedDays").isEmpty())
                .andReturn().getResponse().getContentAsString();
        long updatedVersion = ((Number) JsonPath.read(updatedBody, "$.version")).longValue();

        // 다른 탭이 예전 version으로 수정·보관 해제하면 최신 변경을 덮어쓰지 않는다.
        mockMvc.perform(patch("/api/planner/me/library-places/{id}", id)
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"memo":"예전 탭","closedDays":[],"operatingInfoConfirmed":false,"version":%d}
                                """.formatted(createdVersion)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLACE_UPDATE_CONFLICT"));
        mockMvc.perform(delete("/api/planner/me/library-places/{id}", id)
                        .with(login(accountId)).with(csrf()).param("version", String.valueOf(createdVersion)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLACE_UPDATE_CONFLICT"));
        mockMvc.perform(delete("/api/planner/me/library-places/{id}", id)
                        .with(login(accountId)).with(csrf()))
                .andExpect(status().isBadRequest());

        mockMvc.perform(delete("/api/planner/me/library-places/{id}", id)
                        .with(login(accountId)).with(csrf()).param("version", String.valueOf(updatedVersion)))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/planner/me/library-places").with(login(accountId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalCount").value(0))
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void rejectsInvalidTokenInputAndMissingCsrf() throws Exception {
        long accountId = onboardedAccount();
        String body = """
                {"placeToken":"invalid","memo":"","closedDays":[],"operatingInfoConfirmed":false}
                """;

        mockMvc.perform(post("/api/planner/me/library-places")
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PLACE_TOKEN"));

        mockMvc.perform(post("/api/planner/me/library-places")
                        .with(login(accountId))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
    }

    @Test
    void returnsSortedClosedDaysAndOffsetTimestamps() throws Exception {
        long accountId = onboardedAccount();

        mockMvc.perform(post("/api/planner/me/library-places")
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"placeToken":"%s","memo":"","closedDays":["SUNDAY","MONDAY","WEDNESDAY"],
                                 "operatingInfoConfirmed":true}
                                """.formatted(searchToken(accountId, "kakao-201"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.closedDays[0]").value("MONDAY"))
                .andExpect(jsonPath("$.closedDays[1]").value("WEDNESDAY"))
                .andExpect(jsonPath("$.closedDays[2]").value("SUNDAY"))
                .andExpect(jsonPath("$.closedDaysCheckedAt").value(endsWith("+09:00")))
                // 등록 때 적재된 공공데이터를 확인했으므로(일치는 없어 KAKAO_ONLY) 확인 시각이 남는다.
                .andExpect(jsonPath("$.verificationStatus").value("KAKAO_ONLY"))
                .andExpect(jsonPath("$.publicDataCheckedAt").value(endsWith("+09:00")));
    }

    @Test
    void savesOpeningHoursPerDayAndKeepsThemWhenUpdateLeavesThemOut() throws Exception {
        long accountId = onboardedAccount();

        // 월·화·수 같은 시간, 금요일은 자정 넘김. 정기 휴무인 일요일 시간은 저장하지 않는다.
        String createdBody = mockMvc.perform(post("/api/planner/me/library-places")
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"placeToken":"%s","memo":"","closedDays":["SUNDAY"],"operatingInfoConfirmed":true,
                                 "openingHours":[{"day":"FRIDAY","open":"18:00","close":"02:00"},
                                   {"day":"MONDAY","open":"10:00","close":"21:00"},
                                   {"day":"TUESDAY","open":"10:00","close":"21:00"},
                                   {"day":"WEDNESDAY","open":"10:00","close":"21:00"},
                                   {"day":"SUNDAY","open":"11:00","close":"20:00"}]}
                                """.formatted(searchToken(accountId, "kakao-hours"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.openingHours.length()").value(4))
                .andExpect(jsonPath("$.openingHours[0].day").value("MONDAY"))
                .andExpect(jsonPath("$.openingHours[0].open").value("10:00"))
                .andExpect(jsonPath("$.openingHours[0].close").value("21:00"))
                .andExpect(jsonPath("$.openingHours[3].day").value("FRIDAY"))
                .andExpect(jsonPath("$.openingHours[3].close").value("02:00"))
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(createdBody, "$.id");
        long version = ((Number) JsonPath.read(createdBody, "$.version")).longValue();

        // 영업 시간을 모르는 화면(작성 화면의 휴무 수정)이 보낸 수정은 시간을 지우지 않는다. 휴무가 된 월요일 시간만 빠진다.
        String keptBody = mockMvc.perform(patch("/api/planner/me/library-places/{id}", id)
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"memo":"","closedDays":["MONDAY"],"operatingInfoConfirmed":true,"version":%d}
                                """.formatted(version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openingHours.length()").value(3))
                .andExpect(jsonPath("$.openingHours[0].day").value("TUESDAY"))
                .andReturn().getResponse().getContentAsString();
        version = ((Number) JsonPath.read(keptBody, "$.version")).longValue();

        mockMvc.perform(patch("/api/planner/me/library-places/{id}", id)
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"memo":"","closedDays":[],"operatingInfoConfirmed":true,"version":%d,
                                 "openingHours":[]}
                                """.formatted(version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openingHours").isEmpty());
    }

    @Test
    void rejectsInvalidOpeningHours() throws Exception {
        long accountId = onboardedAccount();
        String token = searchToken(accountId, "kakao-bad-hours");
        for (String hours : List.of(
                "[{\"day\":\"MONDAY\",\"open\":\"10:00\",\"close\":\"10:00\"}]",
                "[{\"day\":\"MONDAY\",\"open\":\"24:00\",\"close\":\"10:00\"}]",
                "[{\"day\":\"MONDAY\",\"open\":\"9:00\",\"close\":\"18:00\"}]",
                "[{\"day\":\"HOLIDAY\",\"open\":\"09:00\",\"close\":\"18:00\"}]",
                "[{\"day\":\"MONDAY\",\"open\":\"09:00\"}]",
                "[{\"day\":\"MONDAY\",\"open\":\"09:00\",\"close\":\"18:00\"},"
                        + "{\"day\":\"MONDAY\",\"open\":\"10:00\",\"close\":\"19:00\"}]")) {
            mockMvc.perform(post("/api/planner/me/library-places")
                            .with(login(accountId)).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"placeToken":"%s","memo":"","closedDays":[],"operatingInfoConfirmed":true,
                                     "openingHours":%s}
                                    """.formatted(token, hours)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_OPENING_HOURS"));
        }

        // 운영 정보를 확인하지 않았으면 영업 시간을 받지 않는다.
        mockMvc.perform(post("/api/planner/me/library-places")
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"placeToken":"%s","memo":"","closedDays":[],"operatingInfoConfirmed":false,
                                 "openingHours":[{"day":"MONDAY","open":"09:00","close":"18:00"}]}
                                """.formatted(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_OPENING_HOURS"));
    }

    @Test
    void mapsClosedDayAndMemoErrorsToContractCodes() throws Exception {
        long accountId = onboardedAccount();
        String token = searchToken(accountId, "kakao-301");

        mockMvc.perform(post("/api/planner/me/library-places")
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"placeToken":"%s","memo":"","closedDays":["HOLIDAY"],"operatingInfoConfirmed":true}
                                """.formatted(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CLOSED_DAYS"));

        mockMvc.perform(post("/api/planner/me/library-places")
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"placeToken":"%s","memo":"","closedDays":["MONDAY"],"operatingInfoConfirmed":false}
                                """.formatted(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CLOSED_DAYS"));

        mockMvc.perform(post("/api/planner/me/library-places")
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"placeToken":"%s","memo":"%s","closedDays":[],"operatingInfoConfirmed":false}
                                """.formatted(token, "가".repeat(1001))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MEMO_TOO_LONG"));

        mockMvc.perform(post("/api/planner/me/library-places")
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"placeToken":"%s","memo":"","operatingInfoConfirmed":false}
                                """.formatted(token)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        mockMvc.perform(patch("/api/planner/me/library-places/{id}", "not-a-number")
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"memo":"","closedDays":[],"operatingInfoConfirmed":false,"version":0}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("LIBRARY_PLACE_NOT_FOUND"));
    }

    @Test
    void rejectsInvalidSearchAndFilterParametersAsBadRequest() throws Exception {
        long accountId = onboardedAccount();

        mockMvc.perform(get("/api/planner/places/search").with(login(accountId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        mockMvc.perform(get("/api/planner/places/search").with(login(accountId)).param("q", " "))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/planner/places/search").with(login(accountId))
                        .param("q", "카페").param("page", "46"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/planner/places/search").with(login(accountId))
                        .param("q", "카페").param("size", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));
        mockMvc.perform(get("/api/planner/me/library-places").with(login(accountId)).param("category", "병원"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/planner/me/library-places").with(login(accountId)).param("status", "UNKNOWN"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unsupportedMethodReturnsMethodNotAllowedInsteadOfServerError() throws Exception {
        long accountId = onboardedAccount();

        mockMvc.perform(put("/api/planner/me/library-places")
                        .with(login(accountId)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void requiresLoginAndPlannerOnboarding() throws Exception {
        mockMvc.perform(get("/api/planner/me/library-places"))
                .andExpect(status().isUnauthorized());

        long accountId = guestAccount();
        mockMvc.perform(get("/api/planner/me/library-places").with(login(accountId)))
                .andExpect(status().isForbidden());
    }

    private String searchToken(long accountId, String kakaoPlaceId) throws Exception {
        String query = "검색 " + kakaoPlaceId;
        when(kakaoLocalClient.search(query, 1, 15))
                .thenReturn(new KakaoPlaceSearchResult(List.of(place(kakaoPlaceId)), 1, true));
        String body = mockMvc.perform(get("/api/planner/places/search")
                        .with(login(accountId)).param("q", query))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.items[0].placeToken");
    }

    private long onboardedAccount() {
        long accountId = guestAccount();
        plannerProfileService.onboard(accountId, Long.parseLong(region().id()));
        return accountId;
    }

    private long guestAccount() {
        long accountId = accountLinkService.findOrCreateAccount(
                AuthProvider.GOOGLE, "place-library-api-" + UUID.randomUUID());
        guestSetupService.setUp(accountId, new SetupRequest(
                "장소정현", region().id(), true, true, true, false));
        return accountId;
    }

    private RegionOptionResponse region() {
        return regionQueryService.getActiveRegionTree().stream()
                .flatMap(group -> group.travelZones().stream())
                .findFirst().orElseThrow();
    }

    private static KakaoPlaceSnapshot place(String id) {
        return new KakaoPlaceSnapshot(
                id, "안목 바다 카페", PlaceCategory.CAFE, "음식점 > 카페", "033-000-0000",
                "강원 강릉시 견소동 1", "강원 강릉시 해안로 1",
                new BigDecimal("128.9001"), new BigDecimal("37.7001"),
                "https://place.map.kakao.com/101");
    }

    private static RequestPostProcessor login(long accountId) {
        LoginUser loginUser = new LoginUser(accountId, AuthProvider.GOOGLE);
        return authentication(new UsernamePasswordAuthenticationToken(
                loginUser, null, loginUser.getAuthorities()));
    }
}
