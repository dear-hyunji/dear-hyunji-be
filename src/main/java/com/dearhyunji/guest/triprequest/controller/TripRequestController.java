package com.dearhyunji.guest.triprequest.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.guest.triprequest.dto.TripRequestCreatedResponse;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;

@RestController
@RequestMapping("/api/trip-requests")
@Tag(name = "Trip Request", description = "여행자 의뢰서 작성")
public class TripRequestController {

    private final TripRequestCommandService tripRequestCommandService;

    public TripRequestController(TripRequestCommandService tripRequestCommandService) {
        this.tripRequestCommandService = tripRequestCommandService;
    }

    // 새 자원이 생기므로 201. 본문은 id만 → 상세 정보는 GET /api/trip-requests/{id}(F-REQ-04)로 확인.
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "의뢰서 작성",
            description = "최초 설정을 마친 여행자가 여행권역 1~3개와 권역별 일정, 인원, 목적(우선순위 순), 예산, "
                    + "제외 교통수단, 요청사항으로 의뢰서를 등록합니다. 권역은 시작일 순으로 방문 순서가 매겨지고, "
                    + "이동일은 앞 권역 종료일과 다음 권역 시작일이 같아도 됩니다. 오늘 이전 날짜는 받지 않으며, "
                    + "마지막 권역 종료일 23:59에 자동 마감됩니다. 응답은 생성된 의뢰서 id만 반환합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "의뢰서 작성 성공 (id 반환)"),
            @ApiResponse(responseCode = "400", description = "입력 검증 실패 (REGION_REQUIRED, TOO_MANY_REGIONS, "
                    + "DUPLICATE_REGION, REGION_INVALID, INVALID_DATES, OVERLAPPING_REGION_DATES, PAST_DATE, NO_PEOPLE, "
                    + "NO_PURPOSE, INVALID_PURPOSE, INVALID_TRANSPORT, INVALID_BUDGET, NOTES_TOO_LONG)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "409", description = "여행자 최초 설정 필요 (SETUP_REQUIRED)")
    })
    @SecurityRequirement(name = "sessionCookie")
    @SecurityRequirement(name = "csrfHeader")
    TripRequestCreatedResponse create(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @RequestBody TripRequestInput input) {
        long id = tripRequestCommandService.create(loginUser.accountId(), input);
        return new TripRequestCreatedResponse(String.valueOf(id));
    }
}
