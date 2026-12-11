package com.dearhyunji.guest.mypage.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.guest.mypage.dto.UnlockedProposalResponse;
import com.dearhyunji.guest.mypage.service.UnlockedProposalQueryService;

@RestController
@Tag(name = "My Page", description = "유빈이 마이페이지")
public class UnlockedProposalController {

    private final UnlockedProposalQueryService queryService;

    public UnlockedProposalController(UnlockedProposalQueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/api/me/unlocked-proposals")
    @Operation(summary = "열어 본 제안서 목록",
            description = "전체·칸 열기를 한 번이라도 한 제안서를 마지막으로 연 순서대로 돌려줍니다. "
                    + "reviewable은 도장을 내고 연 제안서이고 여행이 끝난 다음 날부터 14일 안이며 아직 후기를 안 썼을 때 true입니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공 (없으면 빈 배열)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "409", description = "여행자 최초 설정 필요 (SETUP_REQUIRED)")
    })
    @SecurityRequirement(name = "sessionCookie")
    List<UnlockedProposalResponse> list(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser) {
        return queryService.list(loginUser.accountId());
    }
}
