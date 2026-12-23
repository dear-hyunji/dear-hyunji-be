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
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.planner.profile.domain.PlannerProfileErrorCode;
import com.dearhyunji.planner.profile.service.port.PlannerProfileReader;
import com.dearhyunji.planner.proposal.domain.ProposalErrorCode;
import com.dearhyunji.planner.proposal.dto.AiPickRequest;
import com.dearhyunji.planner.proposal.dto.AiPickResponse;
import com.dearhyunji.planner.proposal.dto.MyProposalRowResponse;
import com.dearhyunji.planner.proposal.dto.ProposalDraftDto;
import com.dearhyunji.planner.proposal.dto.ProposalSubmitResponse;
import com.dearhyunji.planner.proposal.dto.RouteResultResponse;
import com.dearhyunji.planner.proposal.dto.ValidationResultResponse;
import com.dearhyunji.planner.proposal.service.ProposalCommandService;
import com.dearhyunji.planner.proposal.service.ProposalQueryService;
import com.dearhyunji.planner.proposal.service.assist.AiPickService;

@RestController
@RequestMapping("/api/planner/me/proposals")
@Tag(name = "Planner Proposal", description = "제안서 작성·임시저장·검증·제출, AI 장소 추천·동선 계산과 내 제안서 목록")
@SecurityRequirement(name = "sessionCookie")
public class PlannerProposalController {

    private final ProposalCommandService commandService;
    private final ProposalQueryService queryService;
    private final AiPickService aiPickService;
    private final PlannerProfileReader plannerProfileReader;

    public PlannerProposalController(ProposalCommandService commandService,
            ProposalQueryService queryService,
            AiPickService aiPickService,
            PlannerProfileReader plannerProfileReader) {
        this.commandService = commandService;
        this.queryService = queryService;
        this.aiPickService = aiPickService;
        this.plannerProfileReader = plannerProfileReader;
    }

    @GetMapping("/draft")
    @Operation(summary = "제안서 작업본 조회", description = "저장한 작업본이 있으면 그대로, 없으면 의뢰서에서 내 활동 권역의 기간만큼 "
            + "빈 Day를 만들어 돌려줍니다(저장하지 않음). 열람됐거나 의뢰서가 마감되면 locked=true입니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 (FORBIDDEN), 내 의뢰서 (SELF_PROPOSAL)"),
            @ApiResponse(responseCode = "404", description = "의뢰서가 없거나 내 활동 권역이 들어 있지 않음 (NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "처음 쓰려는데 마감된 의뢰서 (REQUEST_CLOSED)")
    })
    ProposalDraftDto draft(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @Parameter(description = "의뢰서 ID", required = true) @RequestParam String requestId) {
        return commandService.getDraft(plannerId(loginUser.accountId()), parseId(requestId));
    }

    @PutMapping("/draft")
    @Operation(summary = "제안서 임시저장", description = "작업본만 저장합니다. 제출한 제안서여도 다시 제출하기 전까지 게스트에게 보이는 내용은 "
            + "바뀌지 않습니다. 장소 정보는 장소함(placeId)과 카카오 검색 토큰(placeToken)으로 서버가 채우며, "
            + "KAKAO_DIRECT 칸은 토큰을 즉시 검증해 snapshot만 저장합니다. 운영 정보 미확인 장소도 저장할 수 있습니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "저장 성공. 서버가 정리한 작업본을 돌려줌"),
            @ApiResponse(responseCode = "400", description = "형식 오류 (INVALID_PROPOSAL_DRAFT), 장소 미선택 (MAP_PLACE_REQUIRED), "
                    + "토큰 오류 (INVALID_PLACE_TOKEN, PLACE_TOKEN_EXPIRED), 휴무 요일 오류 (INVALID_CLOSED_DAYS)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 또는 CSRF 토큰 누락 (FORBIDDEN), "
                    + "내 의뢰서 (SELF_PROPOSAL)"),
            @ApiResponse(responseCode = "404", description = "의뢰서 없음 (NOT_FOUND), 장소함에 없는 장소 (LIBRARY_PLACE_NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "열람된 제안서 (PROPOSAL_LOCKED), 마감된 의뢰서 (REQUEST_CLOSED), "
                    + "다른 탭에서 먼저 만듦 (ALREADY_PROPOSED)")
    })
    @SecurityRequirement(name = "csrfHeader")
    ProposalDraftDto saveDraft(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @Parameter(description = "의뢰서 ID", required = true) @RequestParam String requestId,
            @RequestBody ProposalDraftDto request) {
        long tripRequestId = parseId(requestId);
        if (request.requestId() != null && !request.requestId().equals(requestId)) {
            throw new ApiException(ProposalErrorCode.INVALID_PROPOSAL_DRAFT
                    .withMessage("주소의 의뢰서와 본문의 의뢰서가 달라요."));
        }
        return commandService.saveDraft(plannerId(loginUser.accountId()), tripRequestId, request);
    }

    @PostMapping("/validate")
    @Operation(summary = "제안서 제출 전 검증", description = "본문 작업본을 제출과 같은 규칙으로 검증만 하고 저장하지 않습니다. "
            + "칸마다 정기 휴무 중복, 운영 정보 미확인, 확인 후 30일 초과, 장소함 장소의 폐업·폐업 의심을 VIOLATION으로 표시하고, "
            + "빈 Day·전체 가격 초과·미해결 AI 요청사항 충돌까지 problems에 모읍니다. canSubmit=false면 제출이 422로 막힙니다. "
            + "AI 확인 실패만으로는 제출을 막지 않지만, 이전에 발견한 충돌은 해결 확인 전까지 유지합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "검증 완료. 위반이 있어도 200"),
            @ApiResponse(responseCode = "400", description = "형식 오류 (INVALID_PROPOSAL_DRAFT), 장소 미선택 (MAP_PLACE_REQUIRED), "
                    + "토큰 오류 (INVALID_PLACE_TOKEN, PLACE_TOKEN_EXPIRED), 휴무 요일 오류 (INVALID_CLOSED_DAYS)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 또는 CSRF 토큰 누락 (FORBIDDEN), "
                    + "내 의뢰서 (SELF_PROPOSAL)"),
            @ApiResponse(responseCode = "404", description = "의뢰서 없음 (NOT_FOUND), 장소함에 없는 장소 (LIBRARY_PLACE_NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "열람된 제안서 (PROPOSAL_LOCKED), 마감된 의뢰서 (REQUEST_CLOSED)")
    })
    @SecurityRequirement(name = "csrfHeader")
    ValidationResultResponse validate(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @RequestBody ProposalDraftDto request) {
        return commandService.validate(plannerId(loginUser.accountId()), request);
    }

    @PostMapping("/ai-picks")
    @Operation(summary = "AI 장소 추천", description = "내 장소함에서 의뢰서에 맞는 장소를 최대 5곳 추천합니다. 코드가 먼저 폐업·폐업 의심, "
            + "여행 기간 내내 휴무인 장소를 빼고, LLM은 남은 후보 중에서 고르고 이유만 씁니다. LLM이 없거나 실패하면 여행 목적과 "
            + "장소 분류로 대신 추천합니다. 열람·마감으로 더 고칠 수 없는 제안서면 빈 배열입니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "추천 성공. 맞는 장소가 없으면 빈 배열"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 또는 CSRF 토큰 누락 (FORBIDDEN), "
                    + "내 의뢰서 (SELF_PROPOSAL)"),
            @ApiResponse(responseCode = "404", description = "의뢰서가 없거나 내 활동 권역이 들어 있지 않음 (NOT_FOUND)")
    })
    @SecurityRequirement(name = "csrfHeader")
    List<AiPickResponse> aiPicks(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @RequestBody AiPickRequest request) {
        return aiPickService.aiPicks(plannerId(loginUser.accountId()), parseId(request.requestId()));
    }

    @PostMapping("/route")
    @Operation(summary = "동선 계산", description = "본문 작업본의 Day마다 칸 사이 이동 시간과 거리를 장소 좌표로 추정합니다. 저장하지 않습니다. "
            + "직선거리 × 1.3으로 도로 거리를 잡고, 1.2km 이하는 도보, 그보다 멀면 자차·렌터카·대중교통·택시 중 의뢰서에서 "
            + "빼지 않은 수단을 이 순서로 씁니다. 검증과 같은 이유로 고칠 수 없는 제안서는 409입니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "계산 성공"),
            @ApiResponse(responseCode = "400", description = "형식 오류 (INVALID_PROPOSAL_DRAFT), 장소 미선택 (MAP_PLACE_REQUIRED), "
                    + "토큰 오류 (INVALID_PLACE_TOKEN, PLACE_TOKEN_EXPIRED), 휴무 요일 오류 (INVALID_CLOSED_DAYS)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 또는 CSRF 토큰 누락 (FORBIDDEN), "
                    + "내 의뢰서 (SELF_PROPOSAL)"),
            @ApiResponse(responseCode = "404", description = "의뢰서 없음 (NOT_FOUND), 장소함에 없는 장소 (LIBRARY_PLACE_NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "열람된 제안서 (PROPOSAL_LOCKED), 마감된 의뢰서 (REQUEST_CLOSED)")
    })
    @SecurityRequirement(name = "csrfHeader")
    List<RouteResultResponse> route(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @RequestBody ProposalDraftDto request) {
        return commandService.route(plannerId(loginUser.accountId()), request);
    }

    @PostMapping
    @Operation(summary = "제안서 제출", description = "본문 작업본을 서버가 다시 검증해 제출본으로 확정합니다. 규칙 위반이나 미해결 AI 충돌이 있으면 422이고 "
            + "message는 첫 번째 문제입니다. 이미 제출한 제안서는 열람 전까지 다시 제출해 고칠 수 있으며 같은 proposalId를 돌려줍니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "제출 성공"),
            @ApiResponse(responseCode = "400", description = "형식 오류 (INVALID_PROPOSAL_DRAFT), 장소 미선택 (MAP_PLACE_REQUIRED), "
                    + "토큰 오류 (INVALID_PLACE_TOKEN, PLACE_TOKEN_EXPIRED), 휴무 요일 오류 (INVALID_CLOSED_DAYS)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 또는 CSRF 토큰 누락 (FORBIDDEN), "
                    + "내 의뢰서 (SELF_PROPOSAL)"),
            @ApiResponse(responseCode = "404", description = "의뢰서 없음 (NOT_FOUND), 장소함에 없는 장소 (LIBRARY_PLACE_NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "열람된 제안서 (PROPOSAL_LOCKED), 마감된 의뢰서 (REQUEST_CLOSED), "
                    + "다른 탭에서 먼저 만듦 (ALREADY_PROPOSED)"),
            @ApiResponse(responseCode = "422", description = "제출 규칙 위반 또는 미해결 AI 요청사항 충돌 (VALIDATION_FAILED)")
    })
    @SecurityRequirement(name = "csrfHeader")
    ProposalSubmitResponse submit(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @RequestBody ProposalDraftDto request) {
        long plannerId = plannerId(loginUser.accountId());
        // AI 의미 검증은 잠금 밖에서 먼저 받아 두고, 제출 트랜잭션은 그 결과만 쓴다.
        commandService.prepareSubmit(plannerId, request);
        long proposalId = commandService.submit(plannerId, request);
        return new ProposalSubmitResponse(String.valueOf(proposalId));
    }

    @GetMapping
    @Operation(summary = "내 제안서 목록", description = "제출한 제안서만 최근 제출 순으로 돌려줍니다. 임시저장은 빠집니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 (FORBIDDEN)")
    })
    List<MyProposalRowResponse> myProposals(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser) {
        return queryService.myProposals(plannerId(loginUser.accountId()));
    }

    @GetMapping("/drafts")
    @Operation(summary = "임시저장 목록", description = "한 번도 제출하지 않은 작업본만 최근 저장 순으로 돌려줍니다. "
            + "행 모양은 내 제안서 목록과 같고 unlockCount는 항상 0입니다. 이어 쓰기는 GET /draft?requestId=로 엽니다. "
            + "의뢰서가 마감됐으면 editState=LOCKED_EXPIRED입니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 (FORBIDDEN)")
    })
    List<MyProposalRowResponse> myDrafts(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser) {
        return queryService.myDrafts(plannerId(loginUser.accountId()));
    }

    @GetMapping("/{proposalId}")
    @Operation(summary = "제출한 제안서 보기", description = "게스트에게 보이는 제출본을 작업본과 같은 모양으로 돌려줍니다(보기 전용, "
            + "locked=true). 제출 뒤 임시저장한 내용은 들어가지 않습니다. 칸 id는 제출본 칸 ID라 작업본의 칸 id와 다릅니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 (FORBIDDEN)"),
            @ApiResponse(responseCode = "404", description = "없는 제안서, 내 제안서가 아님, 아직 제출하지 않음 (NOT_FOUND)")
    })
    ProposalDraftDto submittedProposal(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @Parameter(description = "제안서 ID", required = true) @PathVariable String proposalId) {
        return queryService.submittedProposal(plannerId(loginUser.accountId()), parseId(proposalId));
    }

    private long plannerId(long accountId) {
        return plannerProfileReader.findByAccountId(accountId)
                .orElseThrow(() -> new ApiException(PlannerProfileErrorCode.PLANNER_PROFILE_NOT_FOUND))
                .plannerId();
    }

    private static long parseId(String value) {
        try {
            long parsed = Long.parseLong(value);
            if (parsed <= 0) {
                throw new NumberFormatException();
            }
            return parsed;
        } catch (NumberFormatException invalidId) {
            throw new ApiException(CommonErrorCode.NOT_FOUND);
        }
    }
}
