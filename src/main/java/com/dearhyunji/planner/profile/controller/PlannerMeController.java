package com.dearhyunji.planner.profile.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.planner.profile.dto.PlannerMeResponse;
import com.dearhyunji.planner.profile.dto.PlannerOnboardingRequest;
import com.dearhyunji.planner.profile.dto.PlannerRegionChangeRequest;
import com.dearhyunji.planner.profile.service.PlannerMeService;

@RestController
@RequestMapping("/api/planner/me")
@Tag(name = "Planner Profile", description = "플래너 내 정보, 최초 온보딩과 활동 여행권역 관리")
public class PlannerMeController {

    private final PlannerMeService plannerMeService;

    public PlannerMeController(PlannerMeService plannerMeService) {
        this.plannerMeService = plannerMeService;
    }

    @GetMapping
    @Operation(
            summary = "플래너 내 정보 조회",
            description = "로그인 계정의 Guest 닉네임, Planner 온보딩 여부와 활동 여행권역, "
                    + "요금제·무료체험 정보를 반환합니다. 온보딩 전에는 onboarded=false, region=null로 반환합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "플래너 내 정보 조회 성공"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)")
    })
    @SecurityRequirement(name = "sessionCookie")
    PlannerMeResponse me(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser) {
        return plannerMeService.me(loginUser.accountId());
    }

    @PostMapping("/onboarding")
    @Operation(
            summary = "플래너 최초 온보딩",
            description = "Guest 최초 설정을 완료한 로그인 계정에 PlannerProfile을 생성하고 활동 여행권역을 등록합니다. "
                    + "startTrial=true이면 시작 시각부터 30일 무료체험을 같은 트랜잭션에서 시작합니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "플래너 온보딩 성공"),
            @ApiResponse(responseCode = "400", description = "활동 여행권역 누락 또는 잘못된 권역"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "409", description = "Guest 최초 설정 필요 (SETUP_REQUIRED), 중복 온보딩 또는 무료체험 재사용")
    })
    @SecurityRequirement(name = "sessionCookie")
    @SecurityRequirement(name = "csrfHeader")
    PlannerMeResponse onboard(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @RequestBody PlannerOnboardingRequest request) {
        return plannerMeService.onboard(loginUser.accountId(), request);
    }

    @PatchMapping("/region")
    @Operation(
            summary = "플래너 활동 여행권역 변경",
            description = "온보딩한 플래너의 활동 여행권역을 변경합니다. 실제 변경은 마지막 변경 후 30일이 지나야 하며, "
                    + "현재 권역을 다시 선택하면 변경 시각을 갱신하지 않습니다.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "활동 여행권역 변경 성공"),
            @ApiResponse(responseCode = "400", description = "활동 여행권역 누락 또는 잘못된 권역"),
            @ApiResponse(responseCode = "401", description = "로그인 필요 (LOGIN_REQUIRED)"),
            @ApiResponse(responseCode = "403", description = "Planner 온보딩 필요 (FORBIDDEN)"),
            @ApiResponse(responseCode = "404", description = "PlannerProfile 없음 (PLANNER_PROFILE_NOT_FOUND)"),
            @ApiResponse(responseCode = "429", description = "마지막 변경 후 30일이 지나지 않음 (REGION_CHANGE_TOO_SOON)")
    })
    @SecurityRequirement(name = "sessionCookie")
    @SecurityRequirement(name = "csrfHeader")
    PlannerMeResponse changeRegion(@Parameter(hidden = true) @AuthenticationPrincipal LoginUser loginUser,
            @RequestBody PlannerRegionChangeRequest request) {
        return plannerMeService.changeRegion(loginUser.accountId(), request);
    }
}
