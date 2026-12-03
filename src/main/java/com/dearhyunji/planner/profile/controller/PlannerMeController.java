package com.dearhyunji.planner.profile.controller;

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
public class PlannerMeController {

    private final PlannerMeService plannerMeService;

    public PlannerMeController(PlannerMeService plannerMeService) {
        this.plannerMeService = plannerMeService;
    }

    @GetMapping
    PlannerMeResponse me(@AuthenticationPrincipal LoginUser loginUser) {
        return plannerMeService.me(loginUser.accountId());
    }

    @PostMapping("/onboarding")
    PlannerMeResponse onboard(@AuthenticationPrincipal LoginUser loginUser,
            @RequestBody PlannerOnboardingRequest request) {
        return plannerMeService.onboard(loginUser.accountId(), request);
    }

    @PatchMapping("/region")
    PlannerMeResponse changeRegion(@AuthenticationPrincipal LoginUser loginUser,
            @RequestBody PlannerRegionChangeRequest request) {
        return plannerMeService.changeRegion(loginUser.accountId(), request);
    }
}
