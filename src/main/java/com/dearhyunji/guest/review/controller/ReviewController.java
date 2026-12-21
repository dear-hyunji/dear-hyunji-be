package com.dearhyunji.guest.review.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.guest.review.domain.ReviewErrorCode;
import com.dearhyunji.guest.review.dto.ReviewRequest;
import com.dearhyunji.guest.review.dto.ReviewTargetResponse;
import com.dearhyunji.guest.review.service.ReviewService;

@RestController
@Tag(name = "Review", description = "여행이 끝난 뒤 연 제안서에 남기는 후기")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping("/api/proposals/{proposalId}/review-target")
    @Operation(summary = "후기 쓸 제안서 정보",
            description = "후기 화면 머리에 보일 제목과 마감일을 돌려줍니다. 작성과 같은 조건을 미리 확인합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "도장을 써서 연 제안서가 아님 (NOT_UNLOCKED)"),
            @ApiResponse(responseCode = "409", description = "SETUP_REQUIRED, REVIEW_NOT_OPEN, REVIEW_CLOSED, "
                    + "ALREADY_REVIEWED")
    })
    @SecurityRequirement(name = "sessionCookie")
    ReviewTargetResponse reviewTarget(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String proposalId) {
        return reviewService.reviewTarget(loginUser.accountId(), parseProposalId(proposalId));
    }

    @PostMapping("/api/proposals/{proposalId}/reviews")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "후기 작성",
            description = "도장을 써서 연 제안서에 여행이 끝난 다음 날부터 14일 동안 한 번 남깁니다. "
                    + "점수는 0~100, 5점 단위이고 글은 200자까지(비워도 됨)입니다. "
                    + "같은 현지에게 같은 달에 쓴 후기는 첫 번째만 현지력에 반영합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "작성 성공"),
            @ApiResponse(responseCode = "400", description = "INVALID_SCORE, REVIEW_TEXT_TOO_LONG"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "도장을 써서 연 제안서가 아님 (NOT_UNLOCKED)"),
            @ApiResponse(responseCode = "409", description = "SETUP_REQUIRED, REVIEW_NOT_OPEN, REVIEW_CLOSED, "
                    + "ALREADY_REVIEWED")
    })
    @SecurityRequirement(name = "sessionCookie")
    @SecurityRequirement(name = "csrfHeader")
    void write(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String proposalId, @RequestBody(required = false) ReviewRequest request) {
        reviewService.write(loginUser.accountId(), parseProposalId(proposalId), request);
    }

    private static long parseProposalId(String raw) {
        try {
            return Long.parseLong(raw.strip());
        } catch (NumberFormatException e) {
            throw new ApiException(ReviewErrorCode.NOT_UNLOCKED);
        }
    }
}
