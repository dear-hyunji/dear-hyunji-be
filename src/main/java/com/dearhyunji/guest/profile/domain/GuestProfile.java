package com.dearhyunji.guest.profile.domain;

import java.time.Duration;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import com.dearhyunji.common.exception.ApiException;

// 유빈이(여행자) 프로필. 계정 하나에 최대 1개(account_id UNIQUE).
// Planner 프로필과는 따로 둔다 → 같은 계정이 두 사이트를 다 써도 섞이지 않게.
@Entity
@Table(
        name = "guest_profiles",
        uniqueConstraints = @UniqueConstraint(name = "uk_guest_profiles_account", columnNames = "account_id"))
public class GuestProfile {

    public static final String WITHDRAWN_NICKNAME = "(탈퇴한 사용자)";

    public static final int REGION_CHANGE_INTERVAL_DAYS = 30;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false, updatable = false)
    private Long accountId;

    @Column(name = "nickname", nullable = false, length = 12)
    private String nickname;

    // 거주 지역(필수). regions 실제 FK, 삭제는 RESTRICT.
    @Column(name = "region_id", nullable = false)
    private Long regionId;

    // 지역 바꾼 시각. 지역 변경 제한(F-MEM-04)에 쓴다.
    @Column(name = "region_changed_at", nullable = false)
    private LocalDateTime regionChangedAt;

    @Column(name = "marketing_agreed", nullable = false)
    private boolean marketingAgreed;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected GuestProfile() {
    }

    private GuestProfile(Long accountId, Nickname nickname, Long regionId, boolean marketingAgreed, LocalDateTime now) {
        this.accountId = accountId;
        this.nickname = nickname.value();
        this.regionId = regionId;
        this.regionChangedAt = now;
        this.marketingAgreed = marketingAgreed;
        this.createdAt = now;
        this.updatedAt = now;
    }

    // 첫 정보 설정 때만 만든다. 닉네임 검증은 Nickname에서 끝난 상태.
    public static GuestProfile setUp(Long accountId, Nickname nickname, Long regionId, boolean marketingAgreed,
            LocalDateTime now) {
        return new GuestProfile(accountId, nickname, regionId, marketingAgreed, now);
    }

    public void changeNickname(Nickname nickname, LocalDateTime now) {
        this.nickname = nickname.value();
        this.updatedAt = now;
    }

    // 탈퇴하면 닉네임만 바꾼다. 후기 작성자처럼 닉네임을 보여 주는 곳이 모두 '(탈퇴한 사용자)'로 보인다.
    public void withdraw(LocalDateTime now) {
        this.nickname = WITHDRAWN_NICKNAME;
        this.updatedAt = now;
    }

    public boolean isInRegion(long otherRegionId) {
        return regionId == otherRegionId;
    }

    public void changeRegion(long newRegionId, LocalDateTime now) {
        if (regionId == newRegionId) {
            return;
        }
        LocalDateTime allowedAt = regionChangedAt.plusDays(REGION_CHANGE_INTERVAL_DAYS);
        if (now.isBefore(allowedAt)) {
            long daysLeft = Math.max(1, (long) Math.ceil(Duration.between(now, allowedAt).toMinutes() / 1440.0));
            throw new ApiException(GuestProfileErrorCode.REGION_CHANGE_TOO_SOON.withMessage(
                    "지역은 30일에 한 번만 바꿀 수 있어요. " + daysLeft + "일 뒤에 다시 해 주세요."));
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

    public String getNickname() {
        return nickname;
    }

    public Long getRegionId() {
        return regionId;
    }

    public LocalDateTime getRegionChangedAt() {
        return regionChangedAt;
    }

    public boolean isMarketingAgreed() {
        return marketingAgreed;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
