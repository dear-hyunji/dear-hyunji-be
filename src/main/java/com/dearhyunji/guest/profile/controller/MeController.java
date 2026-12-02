package com.dearhyunji.guest.profile.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.guest.profile.dto.MeResponse;
import com.dearhyunji.guest.profile.service.MeQueryService;

@RestController
@RequestMapping("/api/me")
public class MeController {

    private final MeQueryService meQueryService;

    public MeController(MeQueryService meQueryService) {
        this.meQueryService = meQueryService;
    }

    // 비로그인도 401 아니고 200 { loggedIn: false } → 유빈이는 로그인 없이 둘러볼 수 있어서.
    @GetMapping
    MeResponse me(@AuthenticationPrincipal LoginUser loginUser) {
        return meQueryService.me(loginUser == null ? null : loginUser.accountId());
    }
}
