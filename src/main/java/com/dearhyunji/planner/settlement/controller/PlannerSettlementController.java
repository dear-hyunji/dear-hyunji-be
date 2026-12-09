package com.dearhyunji.planner.settlement.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.planner.profile.domain.PlannerProfileErrorCode;
import com.dearhyunji.planner.profile.service.port.PlannerProfileReader;
import com.dearhyunji.planner.settlement.dto.SettlementResponse;
import com.dearhyunji.planner.settlement.service.SettlementQueryService;

@RestController
@Tag(name = "Planner Settlement", description = "월별 열람 매출·수수료·지급액")
@SecurityRequirement(name = "sessionCookie")
public class PlannerSettlementController {

    private final SettlementQueryService queryService;
    private final PlannerProfileReader plannerProfileReader;

    public PlannerSettlementController(SettlementQueryService queryService, PlannerProfileReader plannerProfileReader) {
        this.queryService = queryService;
        this.plannerProfileReader = plannerProfileReader;
    }

    @GetMapping("/api/planner/me/settlements")
    @Operation(summary = "월별 정산", description = "열람 매출을 날짜·요금제별로 묶어 돌려줍니다. 수수료율은 열람 시점 요금제 값이고, "
            + "수수료는 1원 미만을 버립니다. 되돌린 열람은 음수로 빠집니다. 정산은 매일 00:30에 어제까지 만들어지므로 "
            + "오늘 열람은 다음 날부터 보입니다. 지급 기능 전까지 paid는 항상 false입니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공. 내역이 없는 달은 빈 rows"),
            @ApiResponse(responseCode = "400", description = "month 형식 오류 (BAD_REQUEST)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 (FORBIDDEN)")
    })
    SettlementResponse settlements(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @Parameter(description = "YYYY-MM. 없으면 이번 달") @RequestParam(required = false) String month) {
        long plannerId = plannerProfileReader.findByAccountId(loginUser.accountId())
                .orElseThrow(() -> new ApiException(PlannerProfileErrorCode.PLANNER_PROFILE_NOT_FOUND))
                .plannerId();
        return queryService.monthly(plannerId, month);
    }
}
