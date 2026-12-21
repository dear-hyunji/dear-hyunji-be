package com.dearhyunji.planner.profile.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.planner.profile.domain.PlannerProfile;
import com.dearhyunji.planner.profile.domain.PlannerProfileErrorCode;
import com.dearhyunji.planner.profile.repository.PlannerProfileRepository;
import com.dearhyunji.planner.profile.service.port.LibraryRegistrationLocker;
import com.dearhyunji.planner.profile.service.port.PlannerProfileReader;
import com.dearhyunji.planner.profile.service.port.PlannerProfileSnapshot;
import com.dearhyunji.planner.profile.service.port.RegisteredRegionReader;
import com.dearhyunji.planner.profile.service.port.RegisteredRegionSnapshot;
import com.dearhyunji.region.service.port.RegionReader;
import com.dearhyunji.region.service.port.RegionSnapshot;

@Service
public class PlannerProfileService implements PlannerProfileReader, RegisteredRegionReader, LibraryRegistrationLocker {

    private final PlannerProfileRepository profileRepository;
    private final RegionReader regionReader;
    private final Clock clock;

    public PlannerProfileService(PlannerProfileRepository profileRepository, RegionReader regionReader, Clock clock) {
        this.profileRepository = profileRepository;
        this.regionReader = regionReader;
        this.clock = clock;
    }

    @Transactional
    public PlannerProfileSnapshot onboard(long accountId, long regionId) {
        RegionSnapshot region = regionReader.getSelectableRegion(regionId);
        if (profileRepository.existsByAccountId(accountId)) {
            throw new ApiException(PlannerProfileErrorCode.PLANNER_ALREADY_ONBOARDED);
        }

        PlannerProfile profile;
        try {
            profile = profileRepository.saveAndFlush(
                    PlannerProfile.onboard(accountId, region.id(), now()));
        } catch (DataIntegrityViolationException duplicated) {
            throw new ApiException(PlannerProfileErrorCode.PLANNER_ALREADY_ONBOARDED);
        }
        return snapshot(profile);
    }

    @Transactional
    public PlannerProfileSnapshot changeRegion(long accountId, long regionId) {
        RegionSnapshot region = regionReader.getSelectableRegion(regionId);
        PlannerProfile profile = profileRepository.findByAccountIdForUpdate(accountId)
                .orElseThrow(() -> new ApiException(PlannerProfileErrorCode.PLANNER_PROFILE_NOT_FOUND));
        profile.changeRegion(region.id(), now());
        return snapshot(profile);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<PlannerProfileSnapshot> findByAccountId(long accountId) {
        return profileRepository.findByAccountId(accountId).map(PlannerProfileService::snapshot);
    }

    @Override
    @Transactional(readOnly = true)
    public PlannerProfileSnapshot getByPlannerId(long plannerId) {
        return profileRepository.findById(plannerId)
                .map(PlannerProfileService::snapshot)
                .orElseThrow(() -> new ApiException(PlannerProfileErrorCode.PLANNER_PROFILE_NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isOnboarded(long accountId) {
        return profileRepository.existsByAccountId(accountId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> findPlannerIdsAfter(long afterId, int size) {
        return profileRepository.findIdsAfter(afterId, PageRequest.ofSize(size));
    }

    @Override
    @Transactional
    public void lockForLibraryRegistration(long plannerId) {
        profileRepository.findByIdForUpdate(plannerId)
                .orElseThrow(() -> new ApiException(PlannerProfileErrorCode.PLANNER_PROFILE_NOT_FOUND));
    }

    @Override
    @Transactional(readOnly = true)
    public RegisteredRegionSnapshot getRegisteredRegion(long plannerId) {
        PlannerProfileSnapshot profile = getByPlannerId(plannerId);
        RegionSnapshot region = regionReader.getRegion(profile.regionId());
        if (region.parentId() == null || region.parentCode() == null || region.parentName() == null) {
            throw new ApiException(PlannerProfileErrorCode.PLANNER_PROFILE_NOT_FOUND);
        }
        return new RegisteredRegionSnapshot(
                profile.plannerId(),
                region.id(),
                region.code(),
                region.name(),
                region.parentId(),
                region.parentCode(),
                region.parentName()
        );
    }

    private static PlannerProfileSnapshot snapshot(PlannerProfile profile) {
        return new PlannerProfileSnapshot(
                profile.getId(),
                profile.getAccountId(),
                profile.getRegionId(),
                profile.getOnboardedAt(),
                profile.getRegionChangedAt()
        );
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }
}
