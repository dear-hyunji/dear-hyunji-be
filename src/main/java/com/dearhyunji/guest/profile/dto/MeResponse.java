package com.dearhyunji.guest.profile.dto;

import java.time.OffsetDateTime;

public record MeResponse(
        boolean loggedIn,
        String nickname,
        RegionResponse region,
        boolean setupDone,
        OffsetDateTime regionChangedAt) {

    // 비로그인.
    public static MeResponse anonymous() {
        return new MeResponse(false, "", null, false, null);
    }

    // 로그인은 했는데 닉네임·지역 설정 전. 프론트는 setupDone=false면 첫 정보 설정 화면으로.
    public static MeResponse beforeSetup() {
        return new MeResponse(true, "", null, false, null);
    }

    // 설정 완료.
    public static MeResponse setUp(String nickname, RegionResponse region, OffsetDateTime regionChangedAt) {
        return new MeResponse(true, nickname, region, true, regionChangedAt);
    }
}
