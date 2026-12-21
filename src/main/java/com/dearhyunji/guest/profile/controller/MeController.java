package com.dearhyunji.guest.profile.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.dearhyunji.auth.security.LoginUser;
import com.dearhyunji.guest.profile.dto.MeResponse;
import com.dearhyunji.guest.profile.dto.NicknameChangeRequest;
import com.dearhyunji.guest.profile.dto.RegionChangeRequest;
import com.dearhyunji.guest.profile.dto.SetupRequest;
import com.dearhyunji.guest.profile.service.GuestSetupService;
import com.dearhyunji.guest.profile.service.MeCommandService;
import com.dearhyunji.guest.profile.service.MeQueryService;
import com.dearhyunji.guest.profile.service.WithdrawService;

@RestController
@RequestMapping("/api/me")
public class MeController {

    private final MeQueryService meQueryService;
    private final GuestSetupService guestSetupService;
    private final MeCommandService meCommandService;
    private final WithdrawService withdrawService;

    public MeController(MeQueryService meQueryService, GuestSetupService guestSetupService,
            MeCommandService meCommandService, WithdrawService withdrawService) {
        this.meQueryService = meQueryService;
        this.guestSetupService = guestSetupService;
        this.meCommandService = meCommandService;
        this.withdrawService = withdrawService;
    }

    // 탈퇴 후 바로 이 세션을 끊는다. 다른 기기 세션은 WithdrawnAccountFilter가 다음 요청에서 끊는다.
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(@AuthenticationPrincipal LoginUser loginUser, HttpServletRequest request) {
        withdrawService.withdraw(loginUser.accountId());
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
    }

    // 비로그인도 401 아니고 200 { loggedIn: false } → 유빈이는 로그인 없이 둘러볼 수 있어서.
    @GetMapping
    MeResponse me(@AuthenticationPrincipal LoginUser loginUser) {
        return meQueryService.me(loginUser == null ? null : loginUser.accountId());
    }

    // 첫 정보 설정. 저장 후 바로 Me를 돌려줘서 프론트가 한 번 더 조회 안 해도 된다.
    @PostMapping("/setup")
    MeResponse setUp(@AuthenticationPrincipal LoginUser loginUser, @RequestBody SetupRequest request) {
        guestSetupService.setUp(loginUser.accountId(), request);
        return meQueryService.me(loginUser.accountId());
    }

    @PatchMapping("/nickname")
    MeResponse changeNickname(@AuthenticationPrincipal LoginUser loginUser,
            @RequestBody NicknameChangeRequest request) {
        meCommandService.changeNickname(loginUser.accountId(), request);
        return meQueryService.me(loginUser.accountId());
    }

    @PatchMapping("/region")
    MeResponse changeRegion(@AuthenticationPrincipal LoginUser loginUser, @RequestBody RegionChangeRequest request) {
        meCommandService.changeRegion(loginUser.accountId(), request);
        return meQueryService.me(loginUser.accountId());
    }
}
