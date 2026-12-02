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

    @GetMapping
    MeResponse me(@AuthenticationPrincipal LoginUser loginUser) {
        return meQueryService.me(loginUser == null ? null : loginUser.accountId());
    }
}
