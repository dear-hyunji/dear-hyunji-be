package com.dearhyunji.planner.proposal.service.assist;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.llm.LlmClient;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.library.service.PlaceLibraryCommandService;
import com.dearhyunji.planner.library.service.PlaceRegistrationCommand;
import com.dearhyunji.planner.profile.service.PlannerProfileService;
import com.dearhyunji.planner.proposal.dto.AiPickResponse;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
class AiPickServiceIntegrationTest {

    @MockitoBean
    LlmClient llmClient;

    @Autowired
    AiPickService aiPickService;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    PlannerProfileService plannerProfileService;

    @Autowired
    PlaceLibraryCommandService placeLibraryCommandService;

    @Autowired
    TripRequestCommandService tripRequestCommandService;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    long zoneId;
    LocalDate base;

    @BeforeEach
    void setUp() {
        zoneId = guestFixture.travelZoneId();
        base = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(30);
    }

    @Test
    void LLM이_없으면_코드가_거른_후보를_목적_순위로_추천한다() {
        long plannerId = planner();
        long requestId = request(); // 목적: 힐링(1순위), 먹거리(2순위), 3일
        long cafe = place(plannerId, "바다 카페", PlaceCategory.CAFE, "", Set.of());
        long restaurant = place(plannerId, "물회집", PlaceCategory.RESTAURANT, "", Set.of());
        place(plannerId, "기념품 가게", PlaceCategory.SHOPPING, "", Set.of());
        long suspect = place(plannerId, "폐업 의심 카페", PlaceCategory.CAFE, "", Set.of());
        jdbcTemplate.update("update place_library_items set status = 'SUSPECT_CLOSED' where id = ?", suspect);
        place(plannerId, "여행 내내 휴무 카페", PlaceCategory.CAFE, "", tripWeekdays());
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.empty());

        List<AiPickResponse> picks = aiPickService.aiPicks(plannerId, requestId);

        assertThat(picks).extracting(AiPickResponse::placeId, AiPickResponse::name, AiPickResponse::reason)
                .containsExactly(
                        tuple(String.valueOf(cafe), "바다 카페", "여행 목적 '힐링'(1순위)에 맞는 카페예요."),
                        tuple(String.valueOf(restaurant), "물회집", "여행 목적 '먹거리'(2순위)에 맞는 식당이에요."));
    }

    @Test
    void 운영_정보를_확인한_장소를_먼저_추천하고_미확인이나_30일_지난_장소는_확인_필요로_표시한다() {
        long plannerId = planner();
        long requestId = request(); // 목적: 힐링(1순위), 먹거리(2순위)
        long unconfirmedCafe = place(plannerId, "미확인 카페", PlaceCategory.CAFE, "", Set.of(), false);
        long staleCafe = place(plannerId, "오래 전 확인 카페", PlaceCategory.CAFE, "", Set.of());
        jdbcTemplate.update("update place_library_items set closed_days_checked_at = ? where id = ?",
                LocalDateTime.now(TimeConfig.BUSINESS_ZONE).minusDays(31), staleCafe);
        long restaurant = place(plannerId, "물회집", PlaceCategory.RESTAURANT, "", Set.of());
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.empty());

        List<AiPickResponse> picks = aiPickService.aiPicks(plannerId, requestId);

        // 목적 점수는 카페(힐링 1순위)가 높아도 운영 정보를 확인한 식당이 먼저다. 두 카페끼리는 장소함 순서를 따른다.
        assertThat(picks).hasSize(3);
        assertThat(picks.getFirst()).extracting(AiPickResponse::placeId, AiPickResponse::needsCheck)
                .containsExactly(String.valueOf(restaurant), false);
        assertThat(picks.subList(1, 3)).extracting(AiPickResponse::placeId, AiPickResponse::needsCheck)
                .containsExactlyInAnyOrder(
                        tuple(String.valueOf(unconfirmedCafe), true),
                        tuple(String.valueOf(staleCafe), true));
    }

    @Test
    void LLM이_미확인_장소를_앞에_골라도_확인한_장소를_먼저_보여주고_후보에_확인_여부를_넘긴다() {
        long plannerId = planner();
        long requestId = request();
        long unconfirmedCafe = place(plannerId, "미확인 카페", PlaceCategory.CAFE, "", Set.of(), false);
        long restaurant = place(plannerId, "물회집", PlaceCategory.RESTAURANT, "", Set.of());
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of("""
                {"picks":[
                  {"id":"%d","reason":"힐링에 맞는 카페"},
                  {"id":"%d","reason":"먹거리에 맞는 식당"}
                ]}
                """.formatted(unconfirmedCafe, restaurant)));

        List<AiPickResponse> picks = aiPickService.aiPicks(plannerId, requestId);

        assertThat(picks).extracting(AiPickResponse::placeId, AiPickResponse::reason, AiPickResponse::needsCheck)
                .containsExactly(
                        tuple(String.valueOf(restaurant), "먹거리에 맞는 식당", false),
                        tuple(String.valueOf(unconfirmedCafe), "힐링에 맞는 카페", true));
        ArgumentCaptor<String> data = ArgumentCaptor.forClass(String.class);
        verify(llmClient).completeJson(eq(AiPickService.SYSTEM_PROMPT), data.capture());
        assertThat(data.getValue())
                .contains("\"id\":\"" + restaurant + "\"", "\"operatingInfoConfirmed\":true")
                .contains("\"id\":\"" + unconfirmedCafe + "\"", "\"operatingInfoConfirmed\":false");
    }

    @Test
    void 의뢰서_권역_안_장소를_먼저_추천하고_권역_밖_장소는_표시한다() {
        // 테스트 의뢰서 권역은 첫 여행권역(도심·서북권: 종로·중구·용산·은평·서대문·마포)이다.
        long plannerId = planner();
        long requestId = request(); // 목적: 힐링(1순위), 먹거리(2순위)
        long outsideCafe = placeAt(plannerId, "구로 카페", PlaceCategory.CAFE, "서울 구로구 구로동 1", true);
        long insideUnconfirmed = placeAt(plannerId, "마포 카페", PlaceCategory.CAFE, "서울 마포구 서교동 1", false);
        long insideRestaurant = placeAt(plannerId, "종로 식당", PlaceCategory.RESTAURANT, "서울 종로구 관철동 1", true);
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.empty());

        List<AiPickResponse> picks = aiPickService.aiPicks(plannerId, requestId);

        // 권역 안 → 운영 정보 확인 → 목적 점수 순. 권역 밖 카페는 목적 점수가 높아도 맨 뒤다.
        assertThat(picks).extracting(AiPickResponse::placeId, AiPickResponse::outsideRegion, AiPickResponse::needsCheck)
                .containsExactly(
                        tuple(String.valueOf(insideRestaurant), false, false),
                        tuple(String.valueOf(insideUnconfirmed), false, true),
                        tuple(String.valueOf(outsideCafe), true, false));
    }

    @Test
    void LLM이_권역_밖_장소를_앞에_골라도_권역_안을_먼저_보여주고_후보에_권역_여부를_넘긴다() {
        long plannerId = planner();
        long requestId = request();
        long outsideCafe = placeAt(plannerId, "구로 카페", PlaceCategory.CAFE, "서울 구로구 구로동 1", true);
        long insideRestaurant = placeAt(plannerId, "종로 식당", PlaceCategory.RESTAURANT, "서울 종로구 관철동 1", true);
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of("""
                {"picks":[
                  {"id":"%d","reason":"힐링에 맞는 카페"},
                  {"id":"%d","reason":"먹거리에 맞는 식당"}
                ]}
                """.formatted(outsideCafe, insideRestaurant)));

        List<AiPickResponse> picks = aiPickService.aiPicks(plannerId, requestId);

        assertThat(picks).extracting(AiPickResponse::placeId, AiPickResponse::outsideRegion)
                .containsExactly(tuple(String.valueOf(insideRestaurant), false), tuple(String.valueOf(outsideCafe), true));
        ArgumentCaptor<String> data = ArgumentCaptor.forClass(String.class);
        verify(llmClient).completeJson(eq(AiPickService.SYSTEM_PROMPT), data.capture());
        assertThat(data.getValue())
                .contains("\"inRequestRegion\":true", "\"inRequestRegion\":false");
    }

    @Test
    void LLM에는_거른_후보와_의뢰서를_데이터로만_넘기고_답에서_후보가_아닌_장소는_버린다() {
        long plannerId = planner();
        long requestId = request();
        long cafe = place(plannerId, "바다 카페", PlaceCategory.CAFE, "오션뷰 2층 창가", Set.of());
        long restaurant = place(plannerId, "물회집", PlaceCategory.RESTAURANT, "", Set.of());
        long suspect = place(plannerId, "폐업 의심 카페", PlaceCategory.CAFE, "", Set.of());
        jdbcTemplate.update("update place_library_items set status = 'SUSPECT_CLOSED' where id = ?", suspect);
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of("""
                {"picks":[
                  {"id":"%d","reason":"힐링 1순위, 메모의 오션뷰 창가가 '조용한 곳' 요청과 맞아요."},
                  {"id":"%d","reason":"후보가 아닌 장소"},
                  {"id":"999999999","reason":"없는 장소"},
                  {"id":"%d","reason":"같은 장소 반복"},
                  {"id":"%d","reason":"  "}
                ]}
                """.formatted(cafe, suspect, cafe, restaurant)));

        List<AiPickResponse> picks = aiPickService.aiPicks(plannerId, requestId);

        assertThat(picks).extracting(AiPickResponse::placeId, AiPickResponse::name, AiPickResponse::reason)
                .containsExactly(tuple(String.valueOf(cafe), "바다 카페",
                        "힐링 1순위, 메모의 오션뷰 창가가 '조용한 곳' 요청과 맞아요."));

        ArgumentCaptor<String> data = ArgumentCaptor.forClass(String.class);
        verify(llmClient).completeJson(eq(AiPickService.SYSTEM_PROMPT), data.capture());
        assertThat(data.getValue())
                .contains("\"id\":\"" + cafe + "\"", "\"memo\":\"오션뷰 2층 창가\"", "\"notes\":\"조용한 곳\"",
                        "\"purposes\":[\"힐링\",\"먹거리\"]", "\"excludedTransports\":[\"렌터카\"]")
                .doesNotContain("폐업 의심 카페");
    }

    @Test
    void 같은_데이터로_다시_열면_LLM을_다시_부르지_않고_장소함이_바뀌면_새로_부르며_연락처는_가려서_보낸다() {
        long plannerId = planner();
        long requestId = request();
        long cafe = place(plannerId, "바다 카페", PlaceCategory.CAFE, "사장님 010-1234-5678", Set.of());
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of(
                "{\"picks\":[{\"id\":\"" + cafe + "\",\"reason\":\"힐링 1순위에 맞아요.\"}]}"));

        List<AiPickResponse> first = aiPickService.aiPicks(plannerId, requestId);
        assertThat(aiPickService.aiPicks(plannerId, requestId)).isEqualTo(first);
        verify(llmClient, times(1)).completeJson(anyString(), anyString());

        place(plannerId, "물회집", PlaceCategory.RESTAURANT, "", Set.of());
        aiPickService.aiPicks(plannerId, requestId);
        ArgumentCaptor<String> data = ArgumentCaptor.forClass(String.class);
        verify(llmClient, times(2)).completeJson(anyString(), data.capture());
        assertThat(data.getValue()).contains("사장님 [연락처]").doesNotContain("010-1234-5678");
    }

    @Test
    void LLM_답이_JSON이_아니거나_쓸_만한_추천이_없으면_목적_순위로_대신_추천한다() {
        long plannerId = planner();
        long requestId = request();
        long cafe = place(plannerId, "바다 카페", PlaceCategory.CAFE, "", Set.of());
        when(llmClient.completeJson(anyString(), anyString()))
                .thenReturn(Optional.of("추천은 다음과 같습니다"))
                .thenReturn(Optional.of("{\"picks\":[{\"id\":\"999999999\",\"reason\":\"없는 장소\"}]}"));

        assertThat(aiPickService.aiPicks(plannerId, requestId)).extracting(AiPickResponse::placeId)
                .containsExactly(String.valueOf(cafe));
        assertThat(aiPickService.aiPicks(plannerId, requestId)).extracting(AiPickResponse::placeId)
                .containsExactly(String.valueOf(cafe));
    }

    @Test
    void 추천_수는_여행_일수에_따라_10곳보다_많을_수_있고_같은_문장을_되풀이한_추천은_버린다() {
        long plannerId = planner();
        long requestId = request(); // 3일 → 최대 15곳
        List<Long> cafes = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            cafes.add(place(plannerId, "카페 " + i, PlaceCategory.CAFE, "메모 " + i, Set.of()));
        }
        StringBuilder answer = new StringBuilder("{\"picks\":[");
        for (int i = 0; i < 16; i++) {
            // 8번째 답이 첫 답 문장을 되풀이한다. 상한(15곳) 안쪽이라 중복 제거가 실제로 돌아야 빠진다.
            String reason = i == 7 ? "메모 0에 바다가 보인다고 적혀 있어요." : "메모 " + i + "에 바다가 보인다고 적혀 있어요.";
            answer.append(i == 0 ? "" : ",").append("{\"id\":\"").append(cafes.get(i))
                    .append("\",\"reason\":\"").append(reason).append("\"}");
        }
        answer.append("]}");
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of(answer.toString()));

        List<AiPickResponse> picks = aiPickService.aiPicks(plannerId, requestId);

        assertThat(picks).hasSize(15);
        assertThat(picks).extracting(AiPickResponse::placeId).doesNotContain(String.valueOf(cafes.get(7)));
        assertThat(picks).extracting(AiPickResponse::placeId).contains(String.valueOf(cafes.get(15)));
    }

    @Test
    void 카페가_많은_장소함도_LLM_후보와_대신_추천에_여러_분류가_섞인다() {
        long plannerId = planner();
        long requestId = request(); // 목적 힐링(카페 1순위) → 먹거리, 3일 → 최대 15곳
        for (int i = 0; i < 45; i++) {
            place(plannerId, "카페 " + i, PlaceCategory.CAFE, "", Set.of());
        }
        List<Long> restaurants = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            restaurants.add(place(plannerId, "식당 " + i, PlaceCategory.RESTAURANT, "", Set.of()));
        }
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.empty());

        List<AiPickResponse> picks = aiPickService.aiPicks(plannerId, requestId);

        // 점수순이면 카페 15곳으로 채워지지만, 분류를 번갈아 놓아 식당 3곳이 모두 들어간다.
        assertThat(picks).hasSize(15);
        assertThat(picks).extracting(AiPickResponse::placeId)
                .contains(restaurants.stream().map(String::valueOf).toArray(String[]::new));
        // LLM 후보 40곳에도 식당이 들어간다(카페 45곳이 점수로 앞서도).
        ArgumentCaptor<String> data = ArgumentCaptor.forClass(String.class);
        verify(llmClient).completeJson(anyString(), data.capture());
        restaurants.forEach(id -> assertThat(data.getValue()).contains("\"" + id + "\""));
    }

    @Test
    void 후보가_없거나_고칠_수_없는_제안서면_LLM을_부르지_않고_빈_목록이다() {
        long plannerId = planner();
        long requestId = request();
        place(plannerId, "여행 내내 휴무 카페", PlaceCategory.CAFE, "", tripWeekdays());

        assertThat(aiPickService.aiPicks(plannerId, requestId)).isEmpty();

        long closedRequestId = request();
        jdbcTemplate.update("update trip_requests set status = 'CLOSED' where id = ?", closedRequestId);
        place(plannerId, "바다 카페", PlaceCategory.CAFE, "", Set.of());
        assertThat(aiPickService.aiPicks(plannerId, closedRequestId)).isEmpty();

        verify(llmClient, never()).completeJson(anyString(), anyString());
    }

    @Test
    void 없는_의뢰서는_404다() {
        long plannerId = planner();

        assertThatThrownBy(() -> aiPickService.aiPicks(plannerId, 999_999_999L))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode().code()).isEqualTo("NOT_FOUND"));
    }

    private Set<ClosedDay> tripWeekdays() {
        Set<ClosedDay> days = EnumSet.noneOf(ClosedDay.class);
        for (int i = 0; i < 3; i++) {
            days.add(ClosedDay.valueOf(base.plusDays(i).getDayOfWeek().name()));
        }
        return days;
    }

    private long planner() {
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, "ai-pick-" + UUID.randomUUID());
        return plannerProfileService.onboard(accountId, zoneId).plannerId();
    }

    private long request() {
        String providerId = "ai-pick-guest-" + UUID.randomUUID();
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, providerId);
        guestFixture.guestProfile(providerId);
        return tripRequestCommandService.create(accountId, new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(zoneId), base, base.plusDays(2))),
                2, 0, List.of("힐링", "먹거리"), 100000, List.of("렌터카"), "조용한 곳", List.of(), null));
    }

    private long place(long plannerId, String name, PlaceCategory category, String memo, Set<ClosedDay> closedDays) {
        return place(plannerId, name, category, memo, closedDays, true);
    }

    private long placeAt(long plannerId, String name, PlaceCategory category, String address,
            boolean operatingInfoConfirmed) {
        return placeLibraryCommandService.register(plannerId, new PlaceRegistrationCommand(
                "ai-" + UUID.randomUUID(), name, category, "분류", null, address, null,
                new BigDecimal("126.98000000"), new BigDecimal("37.57000000"), "https://place.map.kakao.com/1",
                "", Set.of(), operatingInfoConfirmed)).id();
    }

    private long place(long plannerId, String name, PlaceCategory category, String memo, Set<ClosedDay> closedDays,
            boolean operatingInfoConfirmed) {
        return placeLibraryCommandService.register(plannerId, new PlaceRegistrationCommand(
                "ai-" + UUID.randomUUID(), name, category, "분류", null, "강원특별자치도 강릉시 창해로 1", null,
                new BigDecimal("128.90000000"), new BigDecimal("37.75000000"), "https://place.map.kakao.com/1",
                memo, closedDays, operatingInfoConfirmed)).id();
    }
}
