package com.dearhyunji.guest.profile.service;

import java.time.OffsetDateTime;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.profile.domain.GuestProfile;
import com.dearhyunji.guest.profile.dto.MeResponse;
import com.dearhyunji.guest.profile.dto.RegionResponse;
import com.dearhyunji.guest.profile.repository.GuestProfileRepository;
import com.dearhyunji.guest.profile.service.port.GuestProfileReader;
import com.dearhyunji.guest.profile.service.port.GuestProfileSnapshot;
import com.dearhyunji.region.service.port.RegionReader;
import com.dearhyunji.region.service.port.RegionSnapshot;

@Service
public class MeQueryService implements GuestProfileReader {

    private final GuestProfileRepository profileRepository;
    private final RegionReader regionReader;

    public MeQueryService(GuestProfileRepository profileRepository, RegionReader regionReader) {
        this.profileRepository = profileRepository;
        this.regionReader = regionReader;
    }

    @Transactional(readOnly = true)
    public MeResponse me(Long accountId) {
        if (accountId == null) {
            return MeResponse.anonymous();
        }
        // 프로필이 있으면 설정 완료, 없으면 로그인만 한 상태(beforeSetup).
        return profileRepository.findByAccountId(accountId)
                .map(this::toResponse)
                .orElseGet(MeResponse::beforeSetup);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<GuestProfileSnapshot> findByAccountId(long accountId) {
        return profileRepository.findByAccountId(accountId)
                .map(profile -> new GuestProfileSnapshot(
                        profile.getId(),
                        profile.getAccountId(),
                        profile.getNickname(),
                        profile.getRegionId()
                ));
    }

    private MeResponse toResponse(GuestProfile profile) {
        // 지역 이름은 Region Port에서. 비활성 권역이어도 내 지역 표시는 돼야 해서 getRegion.
        RegionSnapshot region = regionReader.getRegion(profile.getRegionId());
        // DB엔 한국 시간 LocalDateTime, API는 시간대 붙인 ISO-8601로.
        OffsetDateTime regionChangedAt = profile.getRegionChangedAt()
                .atZone(TimeConfig.BUSINESS_ZONE)
                .toOffsetDateTime();
        return MeResponse.setUp(profile.getNickname(),
                new RegionResponse(String.valueOf(region.id()), region.parentName(), region.name()),
                regionChangedAt);
    }
}
