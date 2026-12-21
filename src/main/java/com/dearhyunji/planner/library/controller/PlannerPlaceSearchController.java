package com.dearhyunji.planner.library.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.planner.library.dto.PlaceSearchResponse;
import com.dearhyunji.planner.library.service.PlaceSearchService;

@Validated
@RestController
@RequestMapping("/api/planner/places")
@Tag(name = "Planner Place Search", description = "플래너 전용 카카오 장소 검색과 장소 선택 토큰 발급")
public class PlannerPlaceSearchController {

    private final PlaceSearchService placeSearchService;

    public PlannerPlaceSearchController(PlaceSearchService placeSearchService) {
        this.placeSearchService = placeSearchService;
    }

    @GetMapping("/search")
    @Operation(
            summary = "카카오 장소 검색",
            description = "카카오 Local API에서 장소를 검색하고 각 결과에 10분 동안 유효한 placeToken을 발급합니다. "
                    + "프론트는 장소 정보를 직접 수정해 보내지 않고 등록 요청에 placeToken을 그대로 사용합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "검색 성공"),
            @ApiResponse(responseCode = "400", description = "검색어 또는 페이지 범위 오류"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 (FORBIDDEN)"),
            @ApiResponse(responseCode = "502", description = "카카오 응답 처리 실패 (KAKAO_PLACE_API_ERROR)"),
            @ApiResponse(responseCode = "503", description = "카카오 API 사용 불가 (KAKAO_PLACE_API_UNAVAILABLE)"),
            @ApiResponse(responseCode = "504", description = "카카오 API 시간 초과 (KAKAO_PLACE_API_TIMEOUT)")
    })
    @SecurityRequirement(name = "sessionCookie")
    PlaceSearchResponse search(
            @Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @RequestParam("q") @NotBlank @Size(max = 100) String query,
            @RequestParam(defaultValue = "1") @Min(1) @Max(45) int page,
            @RequestParam(defaultValue = "15") @Min(1) @Max(15) int size) {
        return PlaceSearchResponse.from(placeSearchService.search(query, page, size));
    }
}
