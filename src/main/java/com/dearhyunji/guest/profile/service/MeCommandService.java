package com.dearhyunji.guest.profile.service;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.guest.profile.domain.GuestProfile;
import com.dearhyunji.guest.profile.domain.GuestProfileErrorCode;
import com.dearhyunji.guest.profile.domain.Nickname;
import com.dearhyunji.guest.profile.dto.NicknameChangeRequest;
import com.dearhyunji.guest.profile.dto.RegionChangeRequest;
import com.dearhyunji.guest.profile.repository.GuestProfileRepository;
import com.dearhyunji.region.service.RegionErrorCode;
import com.dearhyunji.region.service.port.RegionReader;
import com.dearhyunji.region.service.port.RegionSnapshot;

@Service
public class MeCommandService {

    private final GuestProfileRepository profileRepository;
    private final RegionReader regionReader;
    private final Clock clock;

    public MeCommandService(GuestProfileRepository profileRepository, RegionReader regionReader, Clock clock) {
        this.profileRepository = profileRepository;
        this.regionReader = regionReader;
        this.clock = clock;
    }

    @Transactional
    public void changeNickname(long accountId, NicknameChangeRequest request) {
        Nickname nickname = Nickname.of(request.nickname());
        lockProfile(accountId).changeNickname(nickname, LocalDateTime.now(clock));
    }

    @Transactional
    public void changeRegion(long accountId, RegionChangeRequest request) {
        long regionId = parseRegionId(request.regionId());
        GuestProfile profile = lockProfile(accountId);
        if (profile.isInRegion(regionId)) {
            return;
        }
        RegionSnapshot region = regionReader.getSelectableRegion(regionId);
        profile.changeRegion(region.id(), LocalDateTime.now(clock));
    }

    private GuestProfile lockProfile(long accountId) {
        return profileRepository.findForUpdateByAccountId(accountId)
                .orElseThrow(() -> new ApiException(GuestProfileErrorCode.SETUP_REQUIRED));
    }

    private static long parseRegionId(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ApiException(GuestProfileErrorCode.REGION_REQUIRED);
        }
        try {
            return Long.parseLong(raw.strip());
        } catch (NumberFormatException e) {
            throw new ApiException(RegionErrorCode.REGION_INVALID);
        }
    }
}
