package com.dearhyunji.guest.payment.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.common.idempotency.IdempotencyKey;
import com.dearhyunji.guest.payment.dto.ChargePackageResponse;
import com.dearhyunji.guest.payment.dto.PaymentRequest;
import com.dearhyunji.guest.payment.dto.PaymentResponse;
import com.dearhyunji.guest.payment.service.ChargePackageQueryService;
import com.dearhyunji.guest.payment.service.PaymentService;

@RestController
@Tag(name = "Payment", description = "도장 충전 상품 조회와 충전 결제")
public class PaymentController {

    private final ChargePackageQueryService chargePackageQueryService;
    private final PaymentService paymentService;

    public PaymentController(ChargePackageQueryService chargePackageQueryService, PaymentService paymentService) {
        this.chargePackageQueryService = chargePackageQueryService;
        this.paymentService = paymentService;
    }

    @GetMapping("/api/charge-packages")
    @Operation(summary = "충전 상품 목록", description = "판매 중인 도장 충전 상품을 표시 순서대로 반환합니다. 1도장 = 100원입니다.")
    @ApiResponse(responseCode = "200", description = "충전 상품 목록 조회 성공")
    List<ChargePackageResponse> chargePackages() {
        return chargePackageQueryService.activePackages();
    }

    @PostMapping("/api/payments")
    @Operation(
            summary = "도장 충전 결제",
            description = "선택한 충전 상품을 결제하고 도장을 적립합니다. 결제 금액은 서버가 상품에서 읽으며, "
                    + "결제 확정과 원장 CHARGE(보너스가 있으면 BONUS)는 같은 트랜잭션에서 기록됩니다. "
                    + "같은 Idempotency-Key로 다시 보내면 첫 결제 결과를 그대로 돌려주고 도장은 한 번만 적립됩니다. "
                    + "프로토타입은 가짜 PG(FakePaymentGateway)로 승인합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "결제 확정 (같은 키 재요청이면 첫 결과)"),
            @ApiResponse(responseCode = "400", description = "IDEMPOTENCY_KEY_REQUIRED, UNKNOWN_PACKAGE"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "402", description = "PG 승인 실패 또는 금액 불일치 (PAYMENT_FAILED)"),
            @ApiResponse(responseCode = "409", description = "SETUP_REQUIRED, IDEMPOTENCY_KEY_REUSED, IDEMPOTENCY_IN_PROGRESS")
    })
    @SecurityRequirement(name = "sessionCookie")
    @SecurityRequirement(name = "csrfHeader")
    PaymentResponse pay(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @Parameter(description = "결제 의도마다 한 번 만든 고유 키 (최대 100자)")
            @RequestHeader(name = IdempotencyKey.HEADER, required = false) String idempotencyKey,
            @RequestBody PaymentRequest request) {
        return paymentService.pay(loginUser.accountId(), IdempotencyKey.from(idempotencyKey), request.packageId());
    }
}
