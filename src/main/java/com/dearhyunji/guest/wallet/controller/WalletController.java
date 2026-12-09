package com.dearhyunji.guest.wallet.controller;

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
import com.dearhyunji.common.pagination.CursorPage;
import com.dearhyunji.guest.wallet.dto.LedgerItemResponse;
import com.dearhyunji.guest.wallet.dto.WalletResponse;
import com.dearhyunji.guest.wallet.service.WalletQueryService;

@RestController
@Tag(name = "Wallet", description = "내 지갑 잔액과 도장 거래 내역")
public class WalletController {

    private final WalletQueryService walletQueryService;

    public WalletController(WalletQueryService walletQueryService) {
        this.walletQueryService = walletQueryService;
    }

    @GetMapping("/api/me/wallet")
    @Operation(summary = "내 도장 잔액", description = "충전 도장(paid)과 보너스 도장(bonus)을 따로 반환합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "잔액 조회 성공"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "409", description = "여행자 최초 설정 필요 (SETUP_REQUIRED)")
    })
    @SecurityRequirement(name = "sessionCookie")
    WalletResponse wallet(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser) {
        return walletQueryService.wallet(loginUser.accountId());
    }

    @GetMapping("/api/me/ledger")
    @Operation(summary = "내 도장 거래 내역",
            description = "원장을 최신순으로 반환합니다. amount는 충전·보너스·되돌림이면 양수, 열람이면 음수입니다. "
                    + "응답의 nextCursor를 다음 요청의 cursor로 넘기면 이어서 조회합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "거래 내역 조회 성공"),
            @ApiResponse(responseCode = "400", description = "limit 범위 오류 (BAD_REQUEST), 잘못된 cursor (INVALID_CURSOR)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "409", description = "여행자 최초 설정 필요 (SETUP_REQUIRED)")
    })
    @SecurityRequirement(name = "sessionCookie")
    CursorPage<LedgerItemResponse> ledger(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @Parameter(description = "이전 응답의 nextCursor") @RequestParam(required = false) String cursor,
            @Parameter(description = "한 번에 가져올 개수 1~100, 기본 20") @RequestParam(required = false) Integer limit) {
        return walletQueryService.ledger(loginUser.accountId(), cursor, limit);
    }
}
