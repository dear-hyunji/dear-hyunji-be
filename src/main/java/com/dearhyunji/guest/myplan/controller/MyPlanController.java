package com.dearhyunji.guest.myplan.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.common.idempotency.IdempotencyKey;
import com.dearhyunji.guest.myplan.dto.MyPlanOrderRequest;
import com.dearhyunji.guest.myplan.dto.MyPlanOrderResponse;
import com.dearhyunji.guest.myplan.dto.MyPlanResponse;
import com.dearhyunji.guest.myplan.dto.MyPlanSaveRequest;
import com.dearhyunji.guest.myplan.service.MyPlanOrderService;
import com.dearhyunji.guest.myplan.service.MyPlanService;

@RestController
@Tag(name = "MyPlan", description = "연 제안서 칸으로 만드는 나만 보는 일정")
public class MyPlanController {

    private final MyPlanService myPlanService;
    private final MyPlanOrderService orderService;

    public MyPlanController(MyPlanService myPlanService, MyPlanOrderService orderService) {
        this.myPlanService = myPlanService;
        this.orderService = orderService;
    }

    @GetMapping("/api/me/trip-requests/{requestId}/my-plan")
    @Operation(summary = "내 일정",
            description = "이 의뢰서에서 연 적 있는 제안서들의 칸을 후보로, 저장해 둔 일정을 날짜별로 돌려줍니다. "
                    + "안 연 가린 칸은 이름 없이 힌트만 오고 고를 수 없습니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "내 의뢰서가 아님 (FORBIDDEN)"),
            @ApiResponse(responseCode = "404", description = "없는 의뢰서 (NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "첫 정보 설정 전 (SETUP_REQUIRED)")
    })
    @SecurityRequirement(name = "sessionCookie")
    MyPlanResponse myPlan(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String requestId) {
        return myPlanService.myPlan(loginUser.accountId(), parseId(requestId));
    }

    @PutMapping("/api/me/trip-requests/{requestId}/my-plan")
    @Operation(summary = "내 일정 저장",
            description = "날짜별 칸 ID 목록으로 통째로 바꿉니다. 보내지 않은 날은 비웁니다. 하루 20칸까지, 같은 칸은 한 번만 담을 수 있습니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "저장 성공"),
            @ApiResponse(responseCode = "400", description = "여행 기간 밖 날짜, 중복 칸, 하루 20칸 초과 (INVALID_MY_PLAN)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "내 의뢰서가 아님 (FORBIDDEN), 안 연 칸 (NOT_UNLOCKED)"),
            @ApiResponse(responseCode = "404", description = "없는 의뢰서 (NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "첫 정보 설정 전 (SETUP_REQUIRED)")
    })
    @SecurityRequirement(name = "sessionCookie")
    @SecurityRequirement(name = "csrfHeader")
    MyPlanResponse save(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String requestId, @RequestBody(required = false) MyPlanSaveRequest request) {
        return myPlanService.save(loginUser.accountId(), parseId(requestId), request);
    }

    @PostMapping("/api/me/trip-requests/{requestId}/my-plan/order")
    @Operation(summary = "하루 동선 최적화",
            description = "그날 고른 칸만으로 AI가 동선을 짜서 새 순서와 그렇게 짠 이유를 돌려줍니다. 저장은 하지 않고 시각도 바꾸지 않습니다. "
                    + "AI에는 여행 목적, 고른 칸의 이름·분류·좌표, 그날 시각 목록만 보냅니다. AI를 못 쓰면 가까운 곳부터 정렬합니다. "
                    + "AI가 순서를 짠 경우만 일정당 3번 무료로 세고 그 뒤로는 1번에 1도장(ROUTE_OPTIMIZE)을 냅니다. "
                    + "AI를 못 쓴 정렬, 같은 입력 다시 보내기, 칸 2개 미만은 세지 않습니다. "
                    + "Idempotency-Key가 필요하고, 같은 키로 다시 오면 처음 응답을 그대로 돌려줍니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "정렬 성공"),
            @ApiResponse(responseCode = "400", description = "여행 기간 밖 날짜, 빈 목록, 중복 칸, 20칸 초과 (INVALID_MY_PLAN), "
                    + "Idempotency-Key 없음 (IDEMPOTENCY_KEY_REQUIRED)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "내 의뢰서가 아님 (FORBIDDEN), 안 연 칸 (NOT_UNLOCKED)"),
            @ApiResponse(responseCode = "404", description = "없는 의뢰서 (NOT_FOUND)"),
            @ApiResponse(responseCode = "402", description = "무료 3번을 다 쓰고 도장 부족 (INSUFFICIENT_STAMPS)"),
            @ApiResponse(responseCode = "409", description = "첫 정보 설정 전 (SETUP_REQUIRED), "
                    + "같은 키에 다른 내용 (IDEMPOTENCY_KEY_REUSED), 같은 요청 처리 중 (IDEMPOTENCY_IN_PROGRESS)")
    })
    @SecurityRequirement(name = "sessionCookie")
    @SecurityRequirement(name = "csrfHeader")
    MyPlanOrderResponse order(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String requestId,
            @RequestHeader(name = IdempotencyKey.HEADER, required = false) String idempotencyKey,
            @RequestBody(required = false) MyPlanOrderRequest request) {
        return orderService.order(loginUser.accountId(), parseId(requestId), IdempotencyKey.from(idempotencyKey),
                request);
    }

    private static long parseId(String raw) {
        try {
            return Long.parseLong(raw.strip());
        } catch (NumberFormatException e) {
            throw new ApiException(CommonErrorCode.NOT_FOUND);
        }
    }
}
