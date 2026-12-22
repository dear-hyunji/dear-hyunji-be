package com.dearhyunji.planner.library.controller;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.LibraryPlaceStatus;
import com.dearhyunji.planner.library.domain.OpeningHours;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.library.domain.PlaceLibraryErrorCode;
import com.dearhyunji.planner.library.dto.ClosedDayValues;
import com.dearhyunji.planner.library.dto.LibraryPlaceListResponse;
import com.dearhyunji.planner.library.dto.LibraryPlaceRequest;
import com.dearhyunji.planner.library.dto.LibraryPlaceResponse;
import com.dearhyunji.planner.library.dto.LibraryPlaceUpdateRequest;
import com.dearhyunji.planner.library.dto.OpeningHoursValue;
import com.dearhyunji.planner.library.dto.PlaceCategoryValue;
import com.dearhyunji.planner.library.service.PlaceLibraryCommandService;
import com.dearhyunji.planner.library.service.PlaceLibraryQueryService;
import com.dearhyunji.planner.library.service.PlaceUpdateCommand;
import com.dearhyunji.planner.profile.domain.PlannerProfileErrorCode;
import com.dearhyunji.planner.profile.service.port.PlannerProfileReader;

@RestController
@RequestMapping("/api/planner/me/library-places")
@Tag(name = "Planner Place Library", description = "플래너 개인 장소함 등록·조회·수정·보관 해제")
@SecurityRequirement(name = "sessionCookie")
public class PlannerPlaceLibraryController {

    private final PlaceLibraryCommandService commandService;
    private final PlaceLibraryQueryService queryService;
    private final PlannerProfileReader plannerProfileReader;

    public PlannerPlaceLibraryController(PlaceLibraryCommandService commandService,
            PlaceLibraryQueryService queryService,
            PlannerProfileReader plannerProfileReader) {
        this.commandService = commandService;
        this.queryService = queryService;
        this.plannerProfileReader = plannerProfileReader;
    }

    @GetMapping
    @Operation(summary = "장소함 조회", description = "현재 플래너의 활성 장소만 최신 등록순으로 조회합니다. 카테고리와 상태 필터는 선택입니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "조회 성공"),
            @ApiResponse(responseCode = "400", description = "지원하지 않는 카테고리·상태 필터 (BAD_REQUEST)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 (FORBIDDEN)")
    })
    LibraryPlaceListResponse places(
            @Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @Parameter(description = "식당, 카페, 숙소, 볼거리, 즐길거리, 쇼핑")
            @RequestParam(required = false) String category,
            @Parameter(description = "OPEN, SUSPECT_CLOSED, CLOSED")
            @RequestParam(required = false) String status) {
        PlaceCategory parsedCategory;
        LibraryPlaceStatus parsedStatus;
        try {
            parsedCategory = PlaceCategoryValue.parse(category);
            parsedStatus = status == null || status.isBlank() ? null : LibraryPlaceStatus.valueOf(status);
        } catch (IllegalArgumentException invalidFilter) {
            throw new ApiException(CommonErrorCode.BAD_REQUEST);
        }
        long plannerId = plannerId(loginUser.accountId());
        List<LibraryPlaceResponse> items = queryService.activePlaces(plannerId, parsedCategory, parsedStatus).stream()
                .map(LibraryPlaceResponse::from)
                .toList();
        return new LibraryPlaceListResponse(
                items, queryService.activeCount(plannerId), (int) PlaceLibraryCommandService.MAX_ACTIVE_PLACES);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            summary = "장소함 등록 또는 복원",
            description = "카카오 검색에서 받은 유효한 placeToken으로 장소를 등록합니다. 보관 해제했던 같은 장소라면 "
                    + "최신 카카오 스냅샷과 입력값으로 복원하며, 신규 등록과 복원 모두 활성 장소 300개 제한을 적용합니다. "
                    + "식당·카페·숙소는 적재된 인허가데이터로 영업 상태를 확인해 verificationStatus를 정합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "등록 또는 복원 성공"),
            @ApiResponse(responseCode = "400", description = "필수값 누락 (BAD_REQUEST), 토큰 오류 (INVALID_PLACE_TOKEN), "
                    + "토큰 만료 (PLACE_TOKEN_EXPIRED), 휴무 요일 오류 (INVALID_CLOSED_DAYS), "
                    + "영업 시간 오류 (INVALID_OPENING_HOURS), 메모 1000자 초과 (MEMO_TOO_LONG)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 또는 CSRF 토큰 누락 (FORBIDDEN)"),
            @ApiResponse(responseCode = "409", description = "이미 활성 장소로 저장됨 (DUPLICATE_PLACE), "
                    + "활성 장소 300개 초과 (LIBRARY_FULL)"),
            @ApiResponse(responseCode = "422", description = "공공데이터에서 이미 폐업한 장소로 확인됨 (PLACE_CLOSED)")
    })
    @SecurityRequirement(name = "csrfHeader")
    LibraryPlaceResponse add(
            @Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @Valid @RequestBody LibraryPlaceRequest request) {
        return LibraryPlaceResponse.from(commandService.register(
                plannerId(loginUser.accountId()), request.placeToken(), request.memo(),
                ClosedDayValues.parse(request.closedDays()), openingHoursOrEmpty(request.openingHours()),
                request.operatingInfoConfirmed()));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "장소함 장소 수정", description = "내부 메모와 정기 휴무·영업 시간을 수정합니다. 운영 정보 확인 완료 시 확인 시각도 갱신합니다. "
                    + "마지막으로 조회한 version을 함께 보내야 하며, 그 사이 다른 탭·기기에서 바뀌었으면 409로 거절합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "수정 성공"),
            @ApiResponse(responseCode = "400", description = "필수값 누락 (BAD_REQUEST), 휴무 요일 오류 (INVALID_CLOSED_DAYS), "
                    + "영업 시간 오류 (INVALID_OPENING_HOURS), 메모 1000자 초과 (MEMO_TOO_LONG)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 또는 CSRF 토큰 누락 (FORBIDDEN)"),
            @ApiResponse(responseCode = "404", description = "활성 장소 없음 (LIBRARY_PLACE_NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "version 불일치 또는 동시 수정 충돌 (PLACE_UPDATE_CONFLICT)")
    })
    @SecurityRequirement(name = "csrfHeader")
    LibraryPlaceResponse update(
            @Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String id,
            @Valid @RequestBody LibraryPlaceUpdateRequest request) {
        return LibraryPlaceResponse.from(commandService.update(
                plannerId(loginUser.accountId()), parseId(id), request.version(),
                new PlaceUpdateCommand(request.memo(), ClosedDayValues.parse(request.closedDays()),
                        OpeningHoursValue.parse(request.openingHours()), request.operatingInfoConfirmed())));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "장소함 보관 해제", description = "장소를 물리 삭제하지 않고 현재 장소함에서 보이지 않도록 보관 해제합니다. "
                    + "마지막으로 조회한 version을 쿼리로 보내야 하며, 그 사이 바뀌었으면 409로 거절합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "보관 해제 성공"),
            @ApiResponse(responseCode = "400", description = "version 누락·형식 오류 (BAD_REQUEST)"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 또는 CSRF 토큰 누락 (FORBIDDEN)"),
            @ApiResponse(responseCode = "404", description = "활성 장소 없음 (LIBRARY_PLACE_NOT_FOUND)"),
            @ApiResponse(responseCode = "409", description = "version 불일치 또는 동시 수정 충돌 (PLACE_UPDATE_CONFLICT)")
    })
    @SecurityRequirement(name = "csrfHeader")
    void remove(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @PathVariable String id,
            @Parameter(description = "마지막으로 조회한 장소의 version", required = true, example = "3")
            @RequestParam long version) {
        commandService.archive(plannerId(loginUser.accountId()), parseId(id), version);
    }

    private static Map<ClosedDay, OpeningHours> openingHoursOrEmpty(List<OpeningHoursValue> values) {
        Map<ClosedDay, OpeningHours> parsed = OpeningHoursValue.parse(values);
        return parsed == null ? Map.of() : parsed;
    }

    private long plannerId(long accountId) {
        return plannerProfileReader.findByAccountId(accountId)
                .orElseThrow(() -> new ApiException(PlannerProfileErrorCode.PLANNER_PROFILE_NOT_FOUND))
                .plannerId();
    }

    private static long parseId(String id) {
        try {
            long parsed = Long.parseLong(id);
            if (parsed <= 0) {
                throw new NumberFormatException();
            }
            return parsed;
        } catch (NumberFormatException invalidId) {
            throw new ApiException(PlaceLibraryErrorCode.LIBRARY_PLACE_NOT_FOUND);
        }
    }
}
