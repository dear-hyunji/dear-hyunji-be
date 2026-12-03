package com.dearhyunji.planner.profile.security;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpMethod;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.planner.profile.service.port.PlannerProfileReader;

public class PlannerOnboardingFilter extends OncePerRequestFilter {

    private static final String PLANNER_PATH_PREFIX = "/api/planner/";
    private static final String PLANNER_ME_PATH = "/api/planner/me";
    private static final String ONBOARDING_PATH = "/api/planner/me/onboarding";

    private final PlannerProfileReader plannerProfileReader;

    public PlannerOnboardingFilter(PlannerProfileReader plannerProfileReader) {
        this.plannerProfileReader = plannerProfileReader;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (!path.startsWith(PLANNER_PATH_PREFIX)) {
            return true;
        }
        boolean profileLookup = path.equals(PLANNER_ME_PATH) && HttpMethod.GET.matches(request.getMethod());
        boolean onboarding = path.equals(ONBOARDING_PATH) && HttpMethod.POST.matches(request.getMethod());
        return profileLookup || onboarding;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof LoginUser loginUser
                && !plannerProfileReader.isOnboarded(loginUser.accountId())) {
            throw new AccessDeniedException("Planner onboarding is required");
        }
        filterChain.doFilter(request, response);
    }
}
