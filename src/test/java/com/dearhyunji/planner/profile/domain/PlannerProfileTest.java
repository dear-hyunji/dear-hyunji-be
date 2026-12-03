package com.dearhyunji.planner.profile.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.dearhyunji.common.exception.ApiException;

class PlannerProfileTest {

    private static final LocalDateTime ONBOARDED_AT = LocalDateTime.of(2026, 12, 3, 9, 0);

    @Test
    void changesRegionAfterThirtyDays() {
        PlannerProfile profile = PlannerProfile.onboard(1L, 10L, ONBOARDED_AT);
        LocalDateTime changedAt = ONBOARDED_AT.plusDays(30);

        profile.changeRegion(20L, changedAt);

        assertThat(profile.getRegionId()).isEqualTo(20L);
        assertThat(profile.getRegionChangedAt()).isEqualTo(changedAt);
        assertThat(profile.getUpdatedAt()).isEqualTo(changedAt);
    }

    @Test
    void rejectsRegionChangeBeforeThirtyDays() {
        PlannerProfile profile = PlannerProfile.onboard(1L, 10L, ONBOARDED_AT);

        assertThatThrownBy(() -> profile.changeRegion(20L, ONBOARDED_AT.plusDays(30).minusNanos(1)))
                .isInstanceOf(ApiException.class)
                .satisfies(exception -> assertThat(((ApiException) exception).errorCode())
                        .isEqualTo(PlannerProfileErrorCode.REGION_CHANGE_TOO_SOON));
        assertThat(profile.getRegionId()).isEqualTo(10L);
    }

    @Test
    void selectingCurrentRegionIsIdempotentDuringCooldown() {
        PlannerProfile profile = PlannerProfile.onboard(1L, 10L, ONBOARDED_AT);

        profile.changeRegion(10L, ONBOARDED_AT.plusDays(1));

        assertThat(profile.getRegionId()).isEqualTo(10L);
        assertThat(profile.getRegionChangedAt()).isEqualTo(ONBOARDED_AT);
    }
}
