package com.dearhyunji.planner.subscription.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.planner.profile.dto.PlannerMeResponse;
import com.dearhyunji.planner.profile.service.PlannerMeService;
import com.dearhyunji.planner.subscription.dto.AutoRenewRequest;
import com.dearhyunji.planner.subscription.dto.PremiumStartRequest;

@RestController
@RequestMapping("/api/planner/me/subscription")
@Tag(name = "Planner Subscription", description = "플래너 요금제: 프리미엄 시작과 자동 갱신")
public class PlannerSubscriptionController {

    private final PlannerMeService plannerMeService;

    public PlannerSubscriptionController(PlannerMeService plannerMeService) {
        this.plannerMeService = plannerMeService;
    }

    @PostMapping
    @Operation(
            summary = "프리미엄 시작",
            description = "결제 시각부터 다음 달 같은 날짜·시각까지(없는 날짜는 말일) 프리미엄을 시작하고 자동 갱신을 켭니다. "
                    + "체험 중이면 남은 체험은 이어 붙이지 않습니다. MVP에서는 실제 PG 결제 없이 seed 상품(9,900원)으로 바로 시작합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "프리미엄 시작 성공. 갱신된 플래너 내 정보"),
            @ApiResponse(responseCode = "400", description = "plan이 PREMIUM이 아님 (INVALID_SUBSCRIPTION_PLAN)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 또는 CSRF 토큰 오류"),
            @ApiResponse(responseCode = "409", description = "이미 프리미엄 이용 중(자동 갱신 해지 포함) (ALREADY_PREMIUM), "
                    + "판매 중인 상품 없음 (PREMIUM_PRODUCT_UNAVAILABLE)")
    })
    @SecurityRequirement(name = "sessionCookie")
    @SecurityRequirement(name = "csrfHeader")
    PlannerMeResponse startPremium(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @RequestBody PremiumStartRequest request) {
        return plannerMeService.startPremium(loginUser.accountId(), request);
    }

    @PatchMapping
    @Operation(
            summary = "자동 갱신 변경",
            description = "체험 중에는 종료 후 프리미엄 자동 전환 여부를 바꿉니다. "
                    + "프리미엄에서 끄면 기간 끝까지 프리미엄을 유지한 뒤 일반으로 바뀌고, 기간 안에 다시 켜면 계속 갱신됩니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "변경 성공. 갱신된 플래너 내 정보"),
            @ApiResponse(responseCode = "400", description = "autoRenew 누락 (AUTO_RENEW_REQUIRED)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 또는 CSRF 토큰 오류"),
            @ApiResponse(responseCode = "409", description = "이용 중인 체험·구독 없음 (SUBSCRIPTION_NOT_IN_PROGRESS)")
    })
    @SecurityRequirement(name = "sessionCookie")
    @SecurityRequirement(name = "csrfHeader")
    PlannerMeResponse changeAutoRenew(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @RequestBody AutoRenewRequest request) {
        return plannerMeService.changeAutoRenew(loginUser.accountId(), request);
    }
}
