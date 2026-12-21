package com.dearhyunji.planner.feed.controller;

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
import com.dearhyunji.planner.feed.dto.FeedSummaryResponse;
import com.dearhyunji.planner.feed.service.PlannerFeedService;
import com.dearhyunji.planner.profile.domain.PlannerProfileErrorCode;
import com.dearhyunji.planner.profile.service.port.PlannerProfileReader;

@RestController
@Tag(name = "Planner Feed", description = "현지 홈 의뢰서 피드")
@SecurityRequirement(name = "sessionCookie")
public class PlannerFeedController {

    private final PlannerFeedService feedService;
    private final PlannerProfileReader plannerProfileReader;

    public PlannerFeedController(PlannerFeedService feedService, PlannerProfileReader plannerProfileReader) {
        this.feedService = feedService;
        this.plannerProfileReader = plannerProfileReader;
    }

    @GetMapping("/api/planner/me/feed")
    @Operation(summary = "의뢰서 피드",
            description = "내 활동 권역 줄이 있는 모집 중 의뢰서를 cursor 페이지로 돌려줍니다. 내가 여행자로 쓴 의뢰서는 빠집니다. "
                    + "sort는 deadline(마감 임박순, 기본)·latest(최신순), hideProposed=true면 이미 제안한 의뢰서를 뺍니다. "
                    + "openCount·zeroProposalCount·libraryCount는 페이지가 아닌 활동 권역 전체 집계입니다. "
                    + "urgent는 자동 마감까지 48시간 이하로 남았을 때 true입니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "400", description = "sort·limit 오류 (BAD_REQUEST), cursor 오류 (INVALID_CURSOR)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 (FORBIDDEN)")
    })
    FeedSummaryResponse feed(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "false") boolean hideProposed,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit) {
        long plannerId = plannerProfileReader.findByAccountId(loginUser.accountId())
                .orElseThrow(() -> new ApiException(PlannerProfileErrorCode.PLANNER_PROFILE_NOT_FOUND))
                .plannerId();
        return feedService.feed(plannerId, sort, hideProposed, cursor, limit);
    }
}
