package com.dearhyunji.planner.proposal.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.planner.proposal.dto.ProposalDetailResponse;
import com.dearhyunji.planner.proposal.dto.ProposalSummaryResponse;
import com.dearhyunji.planner.proposal.service.ReceivedProposalDetailService;
import com.dearhyunji.planner.proposal.service.ReceivedProposalQueryService;
import com.dearhyunji.planner.proposal.service.ReceivedProposalQueryService.ProposalListSort;

@RestController
@Tag(name = "Received Proposal", description = "여행자가 의뢰서로 받은 제안서")
public class ReceivedProposalController {

    private final ReceivedProposalQueryService queryService;
    private final ReceivedProposalDetailService detailService;

    public ReceivedProposalController(ReceivedProposalQueryService queryService,
            ReceivedProposalDetailService detailService) {
        this.queryService = queryService;
        this.detailService = detailService;
    }

    @GetMapping("/api/trip-requests/{tripRequestId}/proposals")
    @Operation(summary = "받은 제안서 목록",
            description = "의뢰서 주인만 봅니다. 임시저장은 빼고 제출·열람·기한 지난 제안서를 돌려줍니다. "
                    + "fullPriceNow는 이 여행자가 칸 열기로 낸 도장을 뺀 남은 전체 열기 가격(모두 열었으면 0), "
                    + "unread는 상세를 연 적도 도장으로 연 적도 없을 때 true입니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공 (없으면 빈 배열)"),
            @ApiResponse(responseCode = "400", description = "알 수 없는 정렬 (BAD_REQUEST)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "내 의뢰서가 아님 (FORBIDDEN)"),
            @ApiResponse(responseCode = "404", description = "없는 의뢰서 (NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "여행자 최초 설정 필요 (SETUP_REQUIRED)")
    })
    @SecurityRequirement(name = "sessionCookie")
    List<ProposalSummaryResponse> list(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String tripRequestId,
            @Parameter(description = "fit(맞춤순, 기본), score(현지력순) 또는 latest(최신순)")
            @RequestParam(required = false) String sort) {
        return queryService.list(loginUser.accountId(), parseId(tripRequestId), ProposalListSort.from(sort));
    }

    @GetMapping("/api/proposals/{proposalId}")
    @Operation(summary = "받은 제안서 상세",
            description = "의뢰서 주인만 봅니다. 이 여행자가 열지 않은 가린 칸은 서버가 place를 비우고 "
                    + "mapPos를 10 단위 대략 위치로만 보냅니다. 처음 열면 목록의 안 읽음 표시가 꺼집니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "내 의뢰서의 제안서가 아님 (FORBIDDEN)"),
            @ApiResponse(responseCode = "404", description = "없거나 임시저장인 제안서 (NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "여행자 최초 설정 필요 (SETUP_REQUIRED)")
    })
    @SecurityRequirement(name = "sessionCookie")
    ProposalDetailResponse detail(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String proposalId) {
        return detailService.detail(loginUser.accountId(), parseId(proposalId));
    }

    private static long parseId(String raw) {
        try {
            return Long.parseLong(raw.strip());
        } catch (NumberFormatException e) {
            throw new ApiException(CommonErrorCode.NOT_FOUND);
        }
    }
}
