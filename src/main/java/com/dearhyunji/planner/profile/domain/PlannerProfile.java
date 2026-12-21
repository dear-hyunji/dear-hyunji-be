package com.dearhyunji.planner.profile.domain;

import java.time.LocalDateTime;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import com.dearhyunji.common.exception.ApiException;

@Entity
@Table(
        name = "planner_profiles",
        uniqueConstraints = @UniqueConstraint(name = "uk_planner_profiles_account", columnNames = "account_id"))
public class PlannerProfile {

    public static final int REGION_CHANGE_INTERVAL_DAYS = 30;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    @Column(name = "region_id", nullable = false)
    private Long regionId;

    @Column(name = "onboarded_at", nullable = false, updatable = false)
    private LocalDateTime onboardedAt;

    @Column(name = "region_changed_at", nullable = false)
    private LocalDateTime regionChangedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected PlannerProfile() {
    }

    private PlannerProfile(long accountId, long regionId, LocalDateTime now) {
        if (accountId <= 0 || regionId <= 0) {
            throw new IllegalArgumentException("accountId and regionId must be positive");
        }
        this.accountId = accountId;
        this.regionId = regionId;
        this.onboardedAt = Objects.requireNonNull(now, "now");
        this.regionChangedAt = now;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static PlannerProfile onboard(long accountId, long regionId, LocalDateTime now) {
        return new PlannerProfile(accountId, regionId, now);
    }

    public void changeRegion(long newRegionId, LocalDateTime now) {
        if (newRegionId <= 0) {
            throw new IllegalArgumentException("newRegionId must be positive");
        }
        Objects.requireNonNull(now, "now");
        if (regionId == newRegionId) {
            return;
        }
        if (now.isBefore(regionChangedAt.plusDays(REGION_CHANGE_INTERVAL_DAYS))) {
            throw new ApiException(PlannerProfileErrorCode.REGION_CHANGE_TOO_SOON);
        }
        this.regionId = newRegionId;
        this.regionChangedAt = now;
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public Long getAccountId() {
        return accountId;
    }

    public Long getRegionId() {
        return regionId;
    }

    public LocalDateTime getOnboardedAt() {
        return onboardedAt;
    }

    public LocalDateTime getRegionChangedAt() {
        return regionChangedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
