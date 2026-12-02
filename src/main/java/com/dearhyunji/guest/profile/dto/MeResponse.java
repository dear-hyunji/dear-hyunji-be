package com.dearhyunji.guest.profile.dto;

public record MeResponse(
        boolean loggedIn,
        String nickname,
        RegionResponse region,
        boolean setupDone,
        String regionChangedAt) {

    public static MeResponse anonymous() {
        return new MeResponse(false, "", null, false, null);
    }

    public static MeResponse beforeSetup() {
        return new MeResponse(true, "", null, false, null);
    }
}
