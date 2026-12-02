package com.dearhyunji.guest.profile.dto;

public record MeResponse(
        boolean loggedIn,
        String nickname,
        RegionResponse region,
        boolean setupDone,
        String regionChangedAt) {

    // 비로그인.
    public static MeResponse anonymous() {
        return new MeResponse(false, "", null, false, null);
    }

    // 로그인은 했는데 닉네임·지역 설정 전. 프론트는 setupDone=false면 첫 정보 설정 화면으로.
    public static MeResponse beforeSetup() {
        return new MeResponse(true, "", null, false, null);
    }
}
