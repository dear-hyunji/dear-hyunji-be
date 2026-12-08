package com.dearhyunji.guest.proposal.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.common.idempotency.IdempotencyKey;
import com.dearhyunji.guest.proposal.domain.UnlockErrorCode;
import com.dearhyunji.guest.proposal.dto.UnlockRequest;
import com.dearhyunji.guest.proposal.dto.UnlockResultResponse;
import com.dearhyunji.guest.proposal.service.UnlockService;

@RestController
@Tag(name = "Unlock", description = "도장으로 제안서의 가린 칸 열기")
public class UnlockController {

    private final UnlockService unlockService;

    public UnlockController(UnlockService unlockService) {
        this.unlockService = unlockService;
    }

    @PostMapping("/api/proposals/{proposalId}/unlocks")
    @Operation(
            summary = "제안서 전체 열기",
            description = "의뢰서 주인이 받은 제안서의 가린 칸을 전부 엽니다. 차감 도장 = max(0, 전체 가격 - 이미 연 칸 가격 합)이고 "
                    + "0이면 원장에 기록하지 않습니다. 열람 시점의 플래너 요금제와 수수료율을 함께 저장합니다. "
                    + "같은 Idempotency-Key로 다시 보내면 첫 결과를 그대로 돌려주고 도장은 한 번만 차감됩니다. "
                    + "칸 하나 열기(scope=SLOT)는 아직 지원하지 않습니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "열기 성공 (같은 키 재요청이면 첫 결과)"),
            @ApiResponse(responseCode = "400", description = "IDEMPOTENCY_KEY_REQUIRED, BAD_REQUEST(scope), "
                    + "SLOT_UNLOCK_NOT_SUPPORTED"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "402", description = "도장 부족 (INSUFFICIENT_STAMPS)"),
            @ApiResponse(responseCode = "403", description = "내 의뢰서에 온 제안서가 아님 (FORBIDDEN)"),
            @ApiResponse(responseCode = "404", description = "없거나 제출되지 않은 제안서 (NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "SETUP_REQUIRED, ALREADY_UNLOCKED, "
                    + "REQUEST_NOT_OPEN_FOR_UNLOCK, IDEMPOTENCY_KEY_REUSED, 기한 지난 제안서 (INVALID_TRANSITION)")
    })
    @SecurityRequirement(name = "sessionCookie")
    @SecurityRequirement(name = "csrfHeader")
    UnlockResultResponse unlock(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String proposalId,
            @Parameter(description = "열기 의도마다 한 번 만든 고유 키 (최대 100자)")
            @RequestHeader(name = IdempotencyKey.HEADER, required = false) String idempotencyKey,
            @RequestBody UnlockRequest request) {
        IdempotencyKey key = IdempotencyKey.from(idempotencyKey);
        String scope = request == null || request.scope() == null ? "" : request.scope().strip();
        if (scope.equals("SLOT")) {
            throw new ApiException(UnlockErrorCode.SLOT_UNLOCK_NOT_SUPPORTED);
        }
        if (!scope.equals("ALL")) {
            throw new ApiException(CommonErrorCode.BAD_REQUEST);
        }
        return unlockService.unlockAll(loginUser.accountId(), key, parseProposalId(proposalId));
    }

    private static long parseProposalId(String raw) {
        try {
            return Long.parseLong(raw.strip());
        } catch (NumberFormatException e) {
            throw new ApiException(CommonErrorCode.NOT_FOUND);
        }
    }
}
