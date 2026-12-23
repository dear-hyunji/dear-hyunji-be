package com.dearhyunji.guest.myplan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.ErrorCode;
import com.dearhyunji.common.idempotency.IdempotencyErrorCode;
import com.dearhyunji.common.idempotency.IdempotencyKey;
import com.dearhyunji.common.llm.LlmCallGuard;
import com.dearhyunji.common.llm.LlmClient;
import com.dearhyunji.common.security.SecurityErrorCode;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.myplan.domain.MyPlanErrorCode;
import com.dearhyunji.guest.myplan.dto.MyPlanCandidateResponse;
import com.dearhyunji.guest.myplan.dto.MyPlanOrderRequest;
import com.dearhyunji.guest.myplan.dto.MyPlanOrderResponse;
import com.dearhyunji.guest.myplan.dto.MyPlanResponse;
import com.dearhyunji.guest.myplan.dto.MyPlanSaveRequest;
import com.dearhyunji.guest.myplan.dto.MyPlanVisit;
import com.dearhyunji.guest.myplan.service.MyPlanOrderService;
import com.dearhyunji.guest.myplan.service.MyPlanService;
import com.dearhyunji.guest.proposal.service.UnlockService;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.domain.WalletErrorCode;
import com.dearhyunji.guest.wallet.service.WalletLedgerService;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
class MyPlanFlowTest {

    @Autowired
    MyPlanService myPlanService;

    @Autowired
    MyPlanOrderService orderService;

    @Autowired
    UnlockService unlockService;

    @Autowired
    WalletLedgerService walletLedgerService;

    @Autowired
    TripRequestCommandService tripRequestCommandService;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @MockitoBean
    LlmClient llmClient;

    final LocalDate start = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(20);

    @Test
    void 연_칸과_공개_칸만_고를_수_있고_안_연_칸은_힌트만_보인다() {
        Fixture f = fixture("myplan-get");

        MyPlanResponse plan = myPlanService.myPlan(f.guest.accountId, f.trip);

        assertThat(plan.days()).extracting(day -> day.date()).containsExactly(start, start.plusDays(1));
        assertThat(plan.candidates()).extracting(MyPlanCandidateResponse::slotId)
                .containsExactly(id(f.secretCafe), id(f.lunch), id(f.secretStay), id(f.otherProposalSlot),
                        id(f.secretSpot));
        MyPlanCandidateResponse cafe = candidate(plan, f.secretCafe);
        assertThat(cafe.selectable()).isTrue();
        assertThat(cafe.name()).isEqualTo("비밀카페");
        assertThat(cafe.hint()).isNull();
        assertThat(cafe.plannerLabel()).isEqualTo(zoneName() + " 현지");
        // 연 칸은 카카오 장소 ID와 현지 설명이 온다(여러 현지가 같은 곳을 추천했는지 세는 데 쓴다).
        assertThat(cafe.placeKey()).isEqualTo("kakao-" + f.proposal + "-1-2");
        assertThat(cafe.note()).isEqualTo("비밀카페 설명");
        MyPlanCandidateResponse spot = candidate(plan, f.secretSpot);
        assertThat(spot.selectable()).isFalse();
        assertThat(spot.name()).isNull();
        assertThat(spot.hint()).isEqualTo("숨은 명소");
        assertThat(spot.placeKey()).isNull();
        assertThat(spot.note()).isNull();
        assertThat(spot.day()).isEqualTo(2);
        // 아무 칸도 열지 않은 다른 제안서의 공개 칸도 결제 없이 고를 수 있다.
        MyPlanCandidateResponse other = candidate(plan, f.otherProposalSlot);
        assertThat(other.selectable()).isTrue();
        assertThat(other.name()).isEqualTo("다른카페");
        assertThat(plan.selected()).containsOnlyKeys(1, 2).allSatisfy((day, ids) -> assertThat(ids).isEmpty());
        assertThat(plan.optimizeFreeLeft()).isEqualTo(3);
    }

    @Test
    void 저장하면_통째로_바뀌고_안_연_칸은_403() {
        Fixture f = fixture("myplan-save");

        MyPlanResponse saved = myPlanService.save(f.guest.accountId, f.trip,
                new MyPlanSaveRequest(Map.of(1, List.of(id(f.secretCafe), id(f.lunch)))));
        assertThat(saved.selected().get(1)).containsExactly(id(f.secretCafe), id(f.lunch));

        myPlanService.save(f.guest.accountId, f.trip, new MyPlanSaveRequest(Map.of(2, List.of(id(f.lunch)))));
        MyPlanResponse reloaded = myPlanService.myPlan(f.guest.accountId, f.trip);
        assertThat(reloaded.selected().get(1)).isEmpty();
        assertThat(reloaded.selected().get(2)).containsExactly(id(f.lunch));

        assertError(() -> myPlanService.save(f.guest.accountId, f.trip,
                new MyPlanSaveRequest(Map.of(1, List.of(id(f.secretSpot))))), MyPlanErrorCode.NOT_UNLOCKED);
        assertError(() -> myPlanService.save(f.guest.accountId, f.trip,
                new MyPlanSaveRequest(Map.of(3, List.of(id(f.lunch))))), MyPlanErrorCode.INVALID_MY_PLAN);
        assertError(() -> myPlanService.save(f.guest.accountId, f.trip,
                new MyPlanSaveRequest(Map.of(1, List.of(id(f.lunch)), 2, List.of(id(f.lunch))))),
                MyPlanErrorCode.INVALID_MY_PLAN);
        assertThat(myPlanService.myPlan(f.guest.accountId, f.trip).selected().get(2)).containsExactly(id(f.lunch));
    }

    @Test
    void 바꾼_방문_시각은_그_칸만_저장하고_빠진_칸은_제안서_시각으로_돌아간다() {
        Fixture f = fixture("myplan-time");
        Map<Integer, List<String>> selected = Map.of(1, List.of(id(f.lunch), id(f.secretCafe)));

        MyPlanResponse saved = myPlanService.save(f.guest.accountId, f.trip,
                new MyPlanSaveRequest(selected, Map.of(id(f.lunch), "09:05")));
        assertThat(saved.selected().get(1)).containsExactly(id(f.lunch), id(f.secretCafe));
        assertThat(saved.times()).containsExactly(Map.entry(id(f.lunch), "09:05"));
        assertThat(myPlanService.myPlan(f.guest.accountId, f.trip).times())
                .containsExactly(Map.entry(id(f.lunch), "09:05"));

        myPlanService.save(f.guest.accountId, f.trip,
                new MyPlanSaveRequest(selected, Map.of(id(f.secretCafe), "23:59")));
        assertThat(myPlanService.myPlan(f.guest.accountId, f.trip).times())
                .containsExactly(Map.entry(id(f.secretCafe), "23:59"));

        for (String bad : List.of("24:00", "9:05", "09:60", "0905", "")) {
            assertError(() -> myPlanService.save(f.guest.accountId, f.trip,
                    new MyPlanSaveRequest(selected, Map.of(id(f.lunch), bad))), MyPlanErrorCode.INVALID_MY_PLAN);
        }
        assertError(() -> myPlanService.save(f.guest.accountId, f.trip,
                new MyPlanSaveRequest(Map.of(1, List.of(id(f.lunch))), Map.of(id(f.secretCafe), "10:00"))),
                MyPlanErrorCode.INVALID_MY_PLAN);
        assertThat(myPlanService.myPlan(f.guest.accountId, f.trip).times())
                .containsExactly(Map.entry(id(f.secretCafe), "23:59"));
    }

    @Test
    void 같은_칸을_하루_3번까지_따로_시각을_두고_담고_연달아_담거나_4번이면_400() {
        Fixture f = fixture("myplan-repeat");
        String lunch = id(f.lunch);
        String cafe = id(f.secretCafe);

        MyPlanResponse saved = myPlanService.save(f.guest.accountId, f.trip, MyPlanSaveRequest.ofVisits(Map.of(1,
                List.of(new MyPlanVisit(lunch, "12:00"), new MyPlanVisit(cafe, null),
                        new MyPlanVisit(lunch, "19:30")))));

        assertThat(saved.selected().get(1)).containsExactly(lunch, cafe, lunch);
        assertThat(myPlanService.myPlan(f.guest.accountId, f.trip).visits().get(1)).containsExactly(
                new MyPlanVisit(lunch, "12:00"), new MyPlanVisit(cafe, null), new MyPlanVisit(lunch, "19:30"));

        assertError(() -> myPlanService.save(f.guest.accountId, f.trip, MyPlanSaveRequest.ofVisits(Map.of(1,
                List.of(new MyPlanVisit(lunch, null), new MyPlanVisit(lunch, null))))),
                MyPlanErrorCode.INVALID_MY_PLAN);
        assertError(() -> myPlanService.save(f.guest.accountId, f.trip, MyPlanSaveRequest.ofVisits(Map.of(1,
                List.of(new MyPlanVisit(lunch, null), new MyPlanVisit(cafe, null), new MyPlanVisit(lunch, null),
                        new MyPlanVisit(cafe, null), new MyPlanVisit(lunch, null), new MyPlanVisit(cafe, null),
                        new MyPlanVisit(lunch, null))))), MyPlanErrorCode.INVALID_MY_PLAN);
        assertError(() -> myPlanService.save(f.guest.accountId, f.trip, MyPlanSaveRequest.ofVisits(Map.of(1,
                List.of(new MyPlanVisit(lunch, "25:00"))))), MyPlanErrorCode.INVALID_MY_PLAN);
        assertThat(myPlanService.myPlan(f.guest.accountId, f.trip).selected().get(1)).containsExactly(lunch, cafe, lunch);
    }

    @Test
    void 남의_의뢰서는_403() {
        Fixture f = fixture("myplan-owner");
        Guest other = guest("myplan-owner-other");

        assertError(() -> myPlanService.myPlan(other.accountId, f.trip), SecurityErrorCode.FORBIDDEN);
    }

    @Test
    void 동선_최적화는_목적과_고른_칸과_그날_시각만_LLM에_보내고_순서와_이유를_돌려준다() {
        Fixture f = fixture("myplan-order");
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of(
                "{\"order\":[\"" + f.lunch + "\",\"" + f.secretCafe + "\"],"
                        + "\"reason\":\"  점심식당에서 먹고 가까운 비밀카페로 가요.  \"}"));

        MyPlanOrderResponse result = orderService.order(f.guest.accountId, f.trip, key(),
                new MyPlanOrderRequest(1, List.of(id(f.secretCafe), id(f.lunch)), Map.of(id(f.lunch), "13:10")));

        assertThat(result.order()).containsExactly(id(f.lunch), id(f.secretCafe));
        assertThat(result.reason()).isEqualTo("점심식당에서 먹고 가까운 비밀카페로 가요.");
        ArgumentCaptor<String> userData = ArgumentCaptor.forClass(String.class);
        verify(llmClient).completeJson(anyString(), userData.capture());
        assertThat(userData.getValue()).contains("비밀카페", "점심식당", "\"purposes\":[\"먹거리\"]",
                        "\"slotTimes\":[\"10:00\",\"13:10\"]")
                .doesNotContain("비밀명소", "숨은 명소", "비밀숙소", "오션뷰 숙소", "12:00",
                        "\"id\":\"" + f.secretSpot + "\"", "\"id\":\"" + f.secretStay + "\"");
    }

    @Test
    void 여러_번_담은_칸은_횟수를_알려_주고_LLM이_연달아_두면_떨어뜨린_가까운_곳_순서로() {
        Fixture f = fixture("myplan-order-repeat");
        String lunch = id(f.lunch);
        String cafe = id(f.secretCafe);
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of(
                "{\"order\":[\"" + cafe + "\",\"" + lunch + "\",\"" + lunch + "\"],\"reason\":\"붙여 둠\"}"));

        MyPlanOrderResponse result = orderService.order(f.guest.accountId, f.trip, key(), MyPlanOrderRequest.ofVisits(1,
                List.of(new MyPlanVisit(lunch, "12:00"), new MyPlanVisit(cafe, "15:00"),
                        new MyPlanVisit(lunch, "19:00"))));

        assertThat(result.order()).containsExactly(lunch, cafe, lunch);
        assertThat(result.reason()).isEqualTo(MyPlanOrderService.FALLBACK_REASON);
        ArgumentCaptor<String> userData = ArgumentCaptor.forClass(String.class);
        verify(llmClient).completeJson(anyString(), userData.capture());
        assertThat(userData.getValue()).contains("\"visits\":2", "\"slotTimes\":[\"12:00\",\"15:00\",\"19:00\"]");

        assertError(() -> orderService.order(f.guest.accountId, f.trip, key(), MyPlanOrderRequest.ofVisits(1,
                List.of(new MyPlanVisit(lunch, null), new MyPlanVisit(lunch, null)))), MyPlanErrorCode.INVALID_MY_PLAN);
    }

    @Test
    void AI를_못_쓸_때는_여행자가_바꾼_시각이_가장_이른_곳에서_출발한다() {
        Fixture f = fixture("myplan-order-start");
        unlockService.unlockAll(f.guest.accountId, IdempotencyKey.from("myplan-start-all"), f.proposal);
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.empty());
        List<String> ids = List.of(id(f.secretCafe), id(f.lunch), id(f.secretStay));

        assertThat(orderService.order(f.guest.accountId, f.trip, key(), new MyPlanOrderRequest(1, ids)).order())
                .containsExactly(id(f.secretCafe), id(f.secretStay), id(f.lunch));
        assertThat(orderService.order(f.guest.accountId, f.trip, key(),
                new MyPlanOrderRequest(1, ids, Map.of(id(f.lunch), "08:00"))).order())
                .containsExactly(id(f.lunch), id(f.secretStay), id(f.secretCafe));
    }

    @Test
    void 안_연_칸이_섞이면_LLM을_부르기_전에_403() {
        Fixture f = fixture("myplan-order-locked");

        assertError(() -> orderService.order(f.guest.accountId, f.trip, key(),
                new MyPlanOrderRequest(1, List.of(id(f.lunch), id(f.secretStay)))), MyPlanErrorCode.NOT_UNLOCKED);

        verify(llmClient, never()).completeJson(anyString(), anyString());
    }

    @Test
    void LLM이_빠뜨리거나_실패하면_가까운_곳부터_정렬하고_숙소도_자리를_강제하지_않는다() {
        Fixture f = fixture("myplan-order-fallback");
        unlockService.unlockAll(f.guest.accountId, IdempotencyKey.from("myplan-fallback-all"), f.proposal);
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of(
                "{\"order\":[\"" + f.lunch + "\"],\"reason\":\"하나만\"}"));

        MyPlanOrderResponse result = orderService.order(f.guest.accountId, f.trip, key(),
                new MyPlanOrderRequest(1, List.of(id(f.secretStay), id(f.lunch), id(f.secretCafe))));

        assertThat(result.order()).containsExactly(id(f.secretCafe), id(f.secretStay), id(f.lunch));
        assertThat(result.reason()).isEqualTo(MyPlanOrderService.FALLBACK_REASON);
    }

    @Test
    void AI가_짠_최적화는_일정당_3번_무료이고_그_뒤로는_1도장이며_같은_키는_다시_내지_않는다() {
        Fixture f = fixture("myplan-charge");
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of(
                "{\"order\":[\"" + f.lunch + "\",\"" + f.secretCafe + "\"],\"reason\":\"점심 먹고 카페\"}"));
        long before = balance(f.guest);

        for (int i = 0; i < 3; i++) {
            MyPlanOrderResponse free = orderService.order(f.guest.accountId, f.trip, key(), request(f, "13:0" + i));
            assertThat(free.spent()).isZero();
            assertThat(free.freeLeft()).isEqualTo(2 - i);
        }
        IdempotencyKey paidKey = key();
        MyPlanOrderResponse paid = orderService.order(f.guest.accountId, f.trip, paidKey, request(f, "13:09"));

        assertThat(paid.spent()).isOne();
        assertThat(paid.freeLeft()).isZero();
        assertThat(balance(f.guest)).isEqualTo(before - 1);
        assertThat(routeOptimizeEntries(f.guest)).isOne();
        assertThat(myPlanService.myPlan(f.guest.accountId, f.trip).optimizeFreeLeft()).isZero();

        // 같은 키로 다시 오면 처음 응답을 그대로 돌려주고 다시 내지 않는다. 다른 내용이면 409.
        assertThat(orderService.order(f.guest.accountId, f.trip, paidKey, request(f, "13:09"))).isEqualTo(paid);
        assertThat(balance(f.guest)).isEqualTo(before - 1);
        assertError(() -> orderService.order(f.guest.accountId, f.trip, paidKey, request(f, "13:08")),
                IdempotencyErrorCode.IDEMPOTENCY_KEY_REUSED);
        verify(llmClient, times(4)).completeJson(anyString(), anyString());

        // 같은 입력은 캐시라 세지도 내지도 않는다. AI를 못 써 가까운 곳부터 정렬해도 무료다.
        assertThat(orderService.order(f.guest.accountId, f.trip, key(), request(f, "13:09")).spent()).isZero();
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.empty());
        MyPlanOrderResponse fallback = orderService.order(f.guest.accountId, f.trip, key(), request(f, "13:07"));
        assertThat(fallback.reason()).isEqualTo(MyPlanOrderService.FALLBACK_REASON);
        assertThat(fallback.spent()).isZero();
        assertThat(balance(f.guest)).isEqualTo(before - 1);
        assertThat(routeOptimizeEntries(f.guest)).isOne();

        // 같은 키 재요청은 그 사이 칸을 고를 수 없게 됐어도 처음 응답을 돌려준다(이미 1도장을 냈다).
        jdbcTemplate.update("delete from unlocks where guest_profile_id = ? and proposal_slot_id = ?",
                f.guest.profileId, f.secretCafe);
        assertThat(orderService.order(f.guest.accountId, f.trip, paidKey, request(f, "13:09"))).isEqualTo(paid);
        assertError(() -> orderService.order(f.guest.accountId, f.trip, key(), request(f, "13:06")),
                MyPlanErrorCode.NOT_UNLOCKED);
    }

    @Test
    void AI가_보낸_순서를_그대로_돌려주면_세지도_내지도_않는다() {
        Fixture f = fixture("myplan-charge-same");
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of(
                "{\"order\":[\"" + f.secretCafe + "\",\"" + f.lunch + "\"],\"reason\":\"이미 좋은 순서예요\"}"));
        long before = balance(f.guest);

        IdempotencyKey sameKey = key();
        MyPlanOrderResponse same = orderService.order(f.guest.accountId, f.trip, sameKey, request(f, "13:00"));

        assertThat(same.order()).containsExactly(id(f.secretCafe), id(f.lunch));
        assertThat(same.reason()).isEqualTo("이미 좋은 순서예요");
        assertThat(same.spent()).isZero();
        assertThat(same.freeLeft()).isEqualTo(3);
        assertThat(same.before()).isEqualTo(same.after());
        assertThat(balance(f.guest)).isEqualTo(before);
        // 세지 않는 기록으로만 남는다(같은 키 재요청용).
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from my_plan_optimize_uses where guest_profile_id = ? and counted = true", Long.class,
                f.guest.profileId)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from my_plan_optimize_uses where guest_profile_id = ? and counted = false", Long.class,
                f.guest.profileId)).isOne();

        // 캐시가 만료되거나 서버가 다시 떠도 같은 키는 AI를 다시 부르지 않고 처음 응답을 돌려준다.
        ReflectionTestUtils.setField(orderService, "callGuard", new LlmCallGuard<MyPlanOrderResponse>(
                Clock.systemUTC(), Duration.ofMinutes(10), 1_000, Duration.ofHours(1), 10));
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of(
                "{\"order\":[\"" + f.lunch + "\",\"" + f.secretCafe + "\"],\"reason\":\"바꾼 순서\"}"));

        assertThat(orderService.order(f.guest.accountId, f.trip, sameKey, request(f, "13:00"))).isEqualTo(same);
        verify(llmClient, times(1)).completeJson(anyString(), anyString());
        assertThat(balance(f.guest)).isEqualTo(before);
        assertThat(myPlanService.myPlan(f.guest.accountId, f.trip).optimizeFreeLeft()).isEqualTo(3);
    }

    @Test
    void 무료를_다_쓰고_도장이_없으면_AI를_부르기_전에_402() {
        Fixture f = fixture("myplan-charge-empty");
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of(
                "{\"order\":[\"" + f.lunch + "\",\"" + f.secretCafe + "\"],\"reason\":\"점심 먹고 카페\"}"));
        for (int i = 0; i < 3; i++) {
            orderService.order(f.guest.accountId, f.trip, key(), request(f, "12:0" + i));
        }
        walletLedgerService.spend(f.guest.profileId, LedgerKind.ROUTE_OPTIMIZE, balance(f.guest), null);

        assertError(() -> orderService.order(f.guest.accountId, f.trip, key(), request(f, "12:09")),
                WalletErrorCode.INSUFFICIENT_STAMPS);

        verify(llmClient, times(3)).completeJson(anyString(), anyString());
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from my_plan_optimize_uses where guest_profile_id = ? and counted = true", Long.class,
                f.guest.profileId)).isEqualTo(3);
    }

    @Test
    void 시간당_한도에_걸려_AI를_안_부르면_도장이_없어도_402가_아니라_무료_정렬() {
        Fixture f = fixture("myplan-charge-limit");
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of(
                "{\"order\":[\"" + f.lunch + "\",\"" + f.secretCafe + "\"],\"reason\":\"점심 먹고 카페\"}"));
        for (int i = 0; i < 3; i++) {
            orderService.order(f.guest.accountId, f.trip, key(), request(f, "12:0" + i));
        }
        walletLedgerService.spend(f.guest.profileId, LedgerKind.ROUTE_OPTIMIZE, balance(f.guest), null);
        // 시간당 10번 중 남은 7번은 AI를 부를 차례라 도장이 없으면 402다.
        for (int i = 0; i < 7; i++) {
            String time = "14:0" + i;
            assertError(() -> orderService.order(f.guest.accountId, f.trip, key(), request(f, time)),
                    WalletErrorCode.INSUFFICIENT_STAMPS);
        }

        MyPlanOrderResponse limited = orderService.order(f.guest.accountId, f.trip, key(), request(f, "15:00"));

        assertThat(limited.reason()).isEqualTo(MyPlanOrderService.FALLBACK_REASON);
        assertThat(limited.spent()).isZero();
        verify(llmClient, times(3)).completeJson(anyString(), anyString());
    }

    @Test
    void 최적화_응답은_보낸_순서와_새_순서의_거리_시간_배지와_의도를_준다() {
        Fixture f = fixture("myplan-route");
        unlockService.unlockAll(f.guest.accountId, IdempotencyKey.from("myplan-route-all"), f.proposal);
        // 위도 37.50(점심) → 37.49(카페) → 37.495(숙소). 카페 → 숙소 → 점심이 되돌아가지 않고 더 짧다.
        when(llmClient.completeJson(anyString(), anyString())).thenReturn(Optional.of(
                "{\"order\":[\"" + f.secretCafe + "\",\"" + f.secretStay + "\",\"" + f.lunch + "\"],"
                        + "\"reason\":\"가까운 순서\"}"));

        MyPlanOrderResponse result = orderService.order(f.guest.accountId, f.trip, key(),
                MyPlanOrderRequest.ofVisits(1, List.of(new MyPlanVisit(id(f.lunch), "10:00"),
                        new MyPlanVisit(id(f.secretCafe), "12:00"), new MyPlanVisit(id(f.secretStay), "18:00"))));

        assertThat(result.before().distanceM()).isGreaterThan(result.after().distanceM());
        assertThat(result.before().minutes()).isPositive();
        assertThat(result.before().badges()).contains("되돌아가는 길");
        assertThat(result.after().badges()).doesNotContain("되돌아가는 길");
        assertThat(result.intents()).contains("가까운 곳끼리", "되돌아가지 않게");
        // 새 순서의 점심식당은 18:00 자리라 식사 시간(17~20시)에 맞는다. 숙소는 마지막이 아니다.
        assertThat(result.intents()).contains("식사 시간에 식당").doesNotContain("숙소는 마지막");
    }

    MyPlanOrderRequest request(Fixture f, String lunchTime) {
        return new MyPlanOrderRequest(1, List.of(id(f.secretCafe), id(f.lunch)), Map.of(id(f.lunch), lunchTime));
    }

    long balance(Guest guest) {
        return walletLedgerService.balance(guest.profileId).total();
    }

    long routeOptimizeEntries(Guest guest) {
        return jdbcTemplate.queryForObject("""
                select count(*) from wallet_ledger_entries e join wallets w on w.id = e.wallet_id
                where w.guest_profile_id = ? and e.kind = 'ROUTE_OPTIMIZE'
                """, Long.class, guest.profileId);
    }

    static IdempotencyKey key() {
        return IdempotencyKey.from("myplan-order-" + UUID.randomUUID());
    }

    record Guest(long accountId, long profileId) {
    }

    record Fixture(Guest guest, long trip, long proposal, long lunch, long secretCafe, long secretStay,
            long secretSpot, long otherProposalSlot) {
    }

    Fixture fixture(String key) {
        Guest guest = guest(key);
        long trip = tripRequestCommandService.create(guest.accountId, new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(guestFixture.travelZoneId()), start, start.plusDays(1))),
                1, 0, List.of("먹거리"), 0, List.of(), "", List.of(), null));
        long proposal = proposal(trip, planner(key + "-planner"));
        long lunch = slot(proposal, 1, 1, "12:00", "RESTAURANT", "점심식당", false, "", "37.50000000");
        long secretCafe = slot(proposal, 1, 2, "10:00", "CAFE", "비밀카페", true, "바다뷰 카페", "37.49000000");
        long secretStay = slot(proposal, 1, 3, "20:00", "ACCOMMODATION", "비밀숙소", true, "오션뷰 숙소", "37.49500000");
        long secretSpot = slot(proposal, 2, 1, "15:00", "ATTRACTION", "비밀명소", true, "숨은 명소", "37.60000000");
        long other = proposal(trip, planner(key + "-planner-2"));
        long otherSlot = slot(other, 2, 1, "11:00", "CAFE", "다른카페", false, "", "37.55000000");
        unlockService.unlockSlot(guest.accountId, IdempotencyKey.from(key + "-slot"), proposal, secretCafe);
        return new Fixture(guest, trip, proposal, lunch, secretCafe, secretStay, secretSpot, otherSlot);
    }

    Guest guest(String providerId) {
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, providerId);
        long profileId = guestFixture.guestProfile(providerId);
        walletLedgerService.credit(profileId, LedgerKind.CHARGE, 100, null);
        return new Guest(accountId, profileId);
    }

    long proposal(long trip, long planner) {
        long rowId = jdbcTemplate.queryForObject(
                "select min(id) from trip_request_regions where trip_request_id = ?", Long.class, trip);
        LocalDateTime now = LocalDateTime.now(TimeConfig.BUSINESS_ZONE);
        jdbcTemplate.update("insert into proposals (planner_id, trip_request_id, trip_request_region_id, region_id, "
                        + "status, full_price, draft_content, first_submitted_at, submitted_at, created_at, updated_at) "
                        + "values (?, ?, ?, ?, 'SUBMITTED', 6, '{}', ?, ?, ?, ?)",
                planner, trip, rowId, guestFixture.travelZoneId(), now, now, now, now);
        return jdbcTemplate.queryForObject(
                "select id from proposals where trip_request_region_id = ? and planner_id = ?", Long.class,
                rowId, planner);
    }

    long slot(long proposal, int day, int order, String time, String category, String name, boolean blind,
            String hint, String latitude) {
        jdbcTemplate.update("insert into proposal_slots (proposal_id, day_no, visit_date, sort_order, source, "
                        + "kakao_place_id, name, category, address_name, longitude, latitude, place_url, "
                        + "closed_days_source, visit_time, note, blind, owner_recommended, price, hint, response, "
                        + "created_at) values (?, ?, ?, ?, 'KAKAO_DIRECT', ?, ?, ?, '주소', 127.0, ?, "
                        + "'https://place.map.kakao.com/1', 'UNCONFIRMED', ?, ?, ?, false, ?, ?, '', ?)",
                proposal, day, start.plusDays(day - 1L), order, "kakao-" + proposal + "-" + day + "-" + order, name,
                category, new java.math.BigDecimal(latitude), time, name + " 설명", blind, blind ? 2 : 0, hint,
                LocalDateTime.now(TimeConfig.BUSINESS_ZONE));
        return jdbcTemplate.queryForObject(
                "select id from proposal_slots where proposal_id = ? and day_no = ? and sort_order = ?", Long.class,
                proposal, day, order);
    }

    long planner(String providerId) {
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.NAVER, providerId);
        LocalDateTime now = LocalDateTime.now(TimeConfig.BUSINESS_ZONE);
        jdbcTemplate.update("insert into planner_profiles "
                        + "(account_id, region_id, onboarded_at, region_changed_at, created_at, updated_at) "
                        + "values (?, ?, ?, ?, ?, ?)",
                accountId, guestFixture.travelZoneId(), now, now, now, now);
        return jdbcTemplate.queryForObject("select id from planner_profiles where account_id = ?", Long.class,
                accountId);
    }

    String zoneName() {
        return jdbcTemplate.queryForObject("select name from regions where id = ?", String.class,
                guestFixture.travelZoneId());
    }

    static MyPlanCandidateResponse candidate(MyPlanResponse plan, long slotId) {
        return plan.candidates().stream().filter(c -> c.slotId().equals(id(slotId))).findFirst().orElseThrow();
    }

    static String id(long id) {
        return String.valueOf(id);
    }

    static void assertError(Runnable call, ErrorCode expected) {
        assertThatThrownBy(call::run)
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(expected));
    }
}
