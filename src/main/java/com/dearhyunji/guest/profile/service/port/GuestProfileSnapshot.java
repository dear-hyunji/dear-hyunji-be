package com.dearhyunji.guest.profile.service.port;

public record GuestProfileSnapshot(
        long guestProfileId,
        long accountId,
        String nickname,
        long regionId
) {
}
