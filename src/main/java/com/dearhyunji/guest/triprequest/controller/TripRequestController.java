package com.dearhyunji.guest.triprequest.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.common.pagination.CursorPage;
import com.dearhyunji.guest.triprequest.dto.ClarifyQuestionResponse;
import com.dearhyunji.guest.triprequest.dto.ClarifyRequest;
import com.dearhyunji.guest.triprequest.dto.MyTripRequestResponse;
import com.dearhyunji.guest.triprequest.dto.TripRequestCardResponse;
import com.dearhyunji.guest.triprequest.dto.TripRequestCreatedResponse;
import com.dearhyunji.guest.triprequest.dto.TripRequestDetailResponse;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestClarifyService;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.guest.triprequest.service.TripRequestQueryService;
import com.dearhyunji.guest.triprequest.service.TripRequestQueryService.FeedSort;
import com.dearhyunji.region.service.RegionErrorCode;

@RestController
@Tag(name = "Trip Request", description = "여행자 의뢰서 작성·마감과 홈 피드·상세·내 의뢰서 조회")
public class TripRequestController {

    private final TripRequestCommandService tripRequestCommandService;
    private final TripRequestQueryService tripRequestQueryService;
    private final TripRequestClarifyService tripRequestClarifyService;

    public TripRequestController(TripRequestCommandService tripRequestCommandService,
            TripRequestQueryService tripRequestQueryService,
            TripRequestClarifyService tripRequestClarifyService) {
        this.tripRequestCommandService = tripRequestCommandService;
        this.tripRequestQueryService = tripRequestQueryService;
        this.tripRequestClarifyService = tripRequestClarifyService;
    }

    @PostMapping("/api/trip-requests/clarify")
    @Operation(
            summary = "AI 되묻기",
            description = "요청사항에서 '매운 거 잘 못 먹어요'처럼 정도가 애매한 조건, 그리고 뺀 이동수단과 어긋나거나 서로 모순되는 "
                    + "이동수단 표현을 AI가 찾아 질문과 선택지를 최대 3개 돌려줍니다. "
                    + "저장은 하지 않으며, 유빈이가 고른 답을 의뢰서 작성·수정의 clarifications에 담아 보내야 저장됩니다. "
                    + "계정당 1시간에 10번까지 부를 수 있고, 같은 요청사항으로 10분 안에 다시 부르면 지난 결과를 돌려주며 횟수에 세지 않습니다. "
                    + "AI 연결이 안 되거나 응답이 잘못되면 빈 목록입니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "질문 목록 (없으면 빈 배열)"),
            @ApiResponse(responseCode = "400", description = "요청사항 1000자 초과 (NOTES_TOO_LONG), 없는 이동수단 (INVALID_TRANSPORT)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "409", description = "여행자 최초 설정 필요 (SETUP_REQUIRED)"),
            @ApiResponse(responseCode = "429", description = "1시간 호출 한도 초과 (TOO_MANY_REQUESTS)")
    })
    @SecurityRequirement(name = "sessionCookie")
    @SecurityRequirement(name = "csrfHeader")
    List<ClarifyQuestionResponse> clarify(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @RequestBody ClarifyRequest request) {
        return tripRequestClarifyService.clarify(loginUser.accountId(), request == null ? null : request.notes(),
                request == null ? null : request.excludedTransports());
    }

    // 새 자원이 생기므로 201. 본문은 id만 → 상세 정보는 GET /api/trip-requests/{id}(F-REQ-04)로 확인.
    @PostMapping("/api/trip-requests")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "의뢰서 작성",
            description = "최초 설정을 마친 여행자가 여행권역 1~3개와 권역별 일정, 인원, 목적(우선순위 순), 예산, "
                    + "제외 교통수단, 요청사항으로 의뢰서를 등록합니다. 권역은 시작일 순으로 방문 순서가 매겨지고, "
                    + "이동일은 앞 권역 종료일과 다음 권역 시작일이 같아도 됩니다. 오늘 이전 날짜는 받지 않으며, "
                    + "마지막 권역 종료일 23:59에 자동 마감됩니다. sourceTripRequestId에 내 이전 의뢰서 id를 넣으면 "
                    + "'이 의뢰서로 새로 쓰기'로 기록됩니다. 응답은 생성된 의뢰서 id만 반환합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "의뢰서 작성 성공 (id 반환)"),
            @ApiResponse(responseCode = "400", description = "입력 검증 실패 (REGION_REQUIRED, TOO_MANY_REGIONS, "
                    + "DUPLICATE_REGION, REGION_INVALID, INVALID_DATES, OVERLAPPING_REGION_DATES, PAST_DATE, NO_PEOPLE, "
                    + "NO_PURPOSE, INVALID_PURPOSE, INVALID_TRANSPORT, INVALID_BUDGET, NOTES_TOO_LONG, INVALID_CLARIFICATION)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "sourceTripRequestId가 내 의뢰서가 아님 (FORBIDDEN)"),
            @ApiResponse(responseCode = "404", description = "없는 sourceTripRequestId (NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "여행자 최초 설정 필요 (SETUP_REQUIRED)")
    })
    @SecurityRequirement(name = "sessionCookie")
    @SecurityRequirement(name = "csrfHeader")
    TripRequestCreatedResponse create(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @RequestBody TripRequestInput input) {
        long id = tripRequestCommandService.create(loginUser.accountId(), input);
        return new TripRequestCreatedResponse(String.valueOf(id));
    }

    // 홈 피드. 로그인 없이 둘러볼 수 있는 공개 GET. regionId가 없으면 전체 권역.
    @GetMapping("/api/trip-requests")
    @Operation(
            summary = "의뢰서 홈 피드",
            description = "로그인 없이 볼 수 있는 의뢰서 카드 목록입니다. 모집 중(OPEN)을 먼저, 그다음 마감(CLOSED)을 보여주고 "
                    + "여행 중·종료 의뢰서는 숨깁니다. 응답의 nextCursor를 다음 요청의 cursor로 넘기면 이어서 조회하며, "
                    + "null이면 마지막 페이지입니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "피드 조회 성공"),
            @ApiResponse(responseCode = "400", description = "잘못된 권역 (REGION_INVALID), 정렬·limit 오류 (BAD_REQUEST), "
                    + "변조됐거나 다른 정렬·권역의 cursor (INVALID_CURSOR)")
    })
    CursorPage<TripRequestCardResponse> feed(
            @Parameter(description = "여행권역 id. 없으면 전체 권역") @RequestParam(required = false) String regionId,
            @Parameter(description = "views(조회수순, 기본) 또는 latest(최신순)") @RequestParam(required = false) String sort,
            @Parameter(description = "이전 응답의 nextCursor") @RequestParam(required = false) String cursor,
            @Parameter(description = "한 번에 가져올 개수 1~100, 기본 20") @RequestParam(required = false) Integer limit) {
        return tripRequestQueryService.feed(parseRegionId(regionId), FeedSort.from(sort), cursor, limit);
    }

    @GetMapping("/api/trip-requests/{id}")
    @Operation(
            summary = "의뢰서 상세",
            description = "의뢰서 한 건의 상세 정보를 반환합니다. 작성자가 아닌 사람이 보면 조회수가 1 올라갑니다. "
                    + "editable은 작성자 본인이고 모집 중이며 받은 제안이 없을 때만 true입니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "상세 조회 성공"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "404", description = "없는 의뢰서 (NOT_FOUND)")
    })
    @SecurityRequirement(name = "sessionCookie")
    TripRequestDetailResponse detail(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String id) {
        Long tripRequestId = parseId(id);
        if (tripRequestId == null) {
            throw new ApiException(CommonErrorCode.NOT_FOUND);
        }
        return tripRequestQueryService.detail(loginUser.accountId(), tripRequestId);
    }

    @PostMapping("/api/trip-requests/{id}/close")
    @Operation(
            summary = "의뢰서 마감",
            description = "작성자가 모집 중(OPEN)인 의뢰서를 직접 마감합니다. 마감 뒤에는 새 제안을 받지 않고, "
                    + "이미 받은 제안의 열람은 계속할 수 있습니다. 응답은 마감된 의뢰서 상세입니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "마감 성공"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "내 의뢰서가 아님 (FORBIDDEN)"),
            @ApiResponse(responseCode = "404", description = "없는 의뢰서 (NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "이미 마감됐거나 여행이 끝난 의뢰서 (INVALID_TRANSITION)")
    })
    @SecurityRequirement(name = "sessionCookie")
    @SecurityRequirement(name = "csrfHeader")
    TripRequestDetailResponse close(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String id) {
        Long tripRequestId = parseId(id);
        if (tripRequestId == null) {
            throw new ApiException(CommonErrorCode.NOT_FOUND);
        }
        tripRequestCommandService.close(loginUser.accountId(), tripRequestId);
        return tripRequestQueryService.detail(loginUser.accountId(), tripRequestId);
    }

    @PutMapping("/api/trip-requests/{id}")
    @Operation(
            summary = "의뢰서 수정",
            description = "작성자가 모집 중이고 받은 제안이 없는 의뢰서를 통째로 고칩니다. 본문과 검증 규칙은 의뢰서 작성과 같고 "
                    + "sourceTripRequestId는 무시합니다. 제안을 하나라도 받았으면 마감하거나 이 의뢰서로 새로 써야 합니다. "
                    + "응답은 고친 의뢰서 상세입니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "수정 성공"),
            @ApiResponse(responseCode = "400", description = "입력 검증 실패 (의뢰서 작성과 같은 코드)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "내 의뢰서가 아님 (FORBIDDEN)"),
            @ApiResponse(responseCode = "404", description = "없는 의뢰서 (NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "마감된 의뢰서 (REQUEST_CLOSED), 제안을 받은 의뢰서 (REQUEST_LOCKED)")
    })
    @SecurityRequirement(name = "sessionCookie")
    @SecurityRequirement(name = "csrfHeader")
    TripRequestDetailResponse revise(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String id, @RequestBody TripRequestInput input) {
        Long tripRequestId = parseId(id);
        if (tripRequestId == null) {
            throw new ApiException(CommonErrorCode.NOT_FOUND);
        }
        tripRequestCommandService.revise(loginUser.accountId(), tripRequestId, input);
        return tripRequestQueryService.detail(loginUser.accountId(), tripRequestId);
    }

    @DeleteMapping("/api/trip-requests/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
            summary = "의뢰서 삭제",
            description = "작성자가 모집 중이고 받은 제안이 없는 의뢰서를 지웁니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "삭제 성공"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "내 의뢰서가 아님 (FORBIDDEN)"),
            @ApiResponse(responseCode = "404", description = "없는 의뢰서 (NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "마감된 의뢰서 (REQUEST_CLOSED), 제안을 받은 의뢰서 (REQUEST_LOCKED)")
    })
    @SecurityRequirement(name = "sessionCookie")
    @SecurityRequirement(name = "csrfHeader")
    void delete(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser, @PathVariable String id) {
        Long tripRequestId = parseId(id);
        if (tripRequestId == null) {
            throw new ApiException(CommonErrorCode.NOT_FOUND);
        }
        tripRequestCommandService.delete(loginUser.accountId(), tripRequestId);
    }

    @GetMapping("/api/me/trip-requests")
    @Operation(summary = "내 의뢰서 목록", description = "로그인한 여행자가 작성한 의뢰서를 최신순으로 반환합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "내 의뢰서 목록 조회 성공"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "409", description = "여행자 최초 설정 필요 (SETUP_REQUIRED)")
    })
    @SecurityRequirement(name = "sessionCookie")
    List<MyTripRequestResponse> myRequests(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser) {
        return tripRequestQueryService.myRequests(loginUser.accountId());
    }

    // 필터 값이 숫자가 아니면 없는 권역과 같은 400 REGION_INVALID.
    private static Long parseRegionId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(raw.strip());
        } catch (NumberFormatException e) {
            throw new ApiException(RegionErrorCode.REGION_INVALID);
        }
    }

    // 공개 JSON의 ID는 문자열(ADR-0003). 숫자가 아니면 없는 것과 같게 본다.
    private static Long parseId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(raw.strip());
        } catch (NumberFormatException e) {
            throw new ApiException(CommonErrorCode.NOT_FOUND);
        }
    }
}
