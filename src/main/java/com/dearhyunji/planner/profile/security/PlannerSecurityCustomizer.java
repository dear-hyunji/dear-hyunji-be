package com.dearhyunji.planner.profile.security;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.stereotype.Component;

import com.dearhyunji.common.security.ApiSecurityCustomizer;
import com.dearhyunji.planner.profile.service.port.PlannerProfileReader;

@Component
public class PlannerSecurityCustomizer implements ApiSecurityCustomizer {

    private final PlannerProfileReader plannerProfileReader;

    public PlannerSecurityCustomizer(PlannerProfileReader plannerProfileReader) {
        this.plannerProfileReader = plannerProfileReader;
    }

    @Override
    public void customize(HttpSecurity http) {
        http.addFilterBefore(new PlannerOnboardingFilter(plannerProfileReader), AuthorizationFilter.class);
    }
}
