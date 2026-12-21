package com.dearhyunji.planner.library.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;

import org.junit.jupiter.api.Test;

class PlaceLibraryItemTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 7, 12, 0);

    @Test
    void registersUnconfirmedPlaceWithoutClosedDays() {
        PlaceLibraryItem item = place(Set.of(), false);

        assertThat(item.getStatus()).isEqualTo(LibraryPlaceStatus.OPEN);
        assertThat(item.getVerificationStatus()).isEqualTo(PlaceVerificationStatus.KAKAO_ONLY);
        assertThat(item.getClosedDaysSource()).isEqualTo(ClosedDaysSource.UNCONFIRMED);
        assertThat(item.getClosedDaysCheckedAt()).isNull();
        assertThat(item.getClosedDays()).isEmpty();
    }

    @Test
    void confirmedEmptyDaysMeansNoRegularClosingDay() {
        PlaceLibraryItem item = place(Set.of(), true);

        assertThat(item.getClosedDaysSource()).isEqualTo(ClosedDaysSource.PLANNER_CONFIRMED);
        assertThat(item.getClosedDaysCheckedAt()).isEqualTo(NOW);
        assertThat(item.getClosedDays()).isEmpty();
    }

    @Test
    void rejectsClosedDaysWithoutOperatingInfoConfirmation() {
        assertThatThrownBy(() -> place(Set.of(ClosedDay.MONDAY), false))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("unconfirmed");
    }

    @Test
    void updatesConfirmationAndArchivesWithoutDeleting() {
        PlaceLibraryItem item = place(Set.of(), false);
        LocalDateTime checkedAt = NOW.plusDays(1);

        item.updateMemoAndClosedDays("화요일 휴무 확인", Set.of(ClosedDay.TUESDAY), true, checkedAt);
        item.archive(checkedAt.plusHours(1));

        assertThat(item.getMemo()).isEqualTo("화요일 휴무 확인");
        assertThat(item.getClosedDays()).containsExactly(ClosedDay.TUESDAY);
        assertThat(item.getClosedDaysCheckedAt()).isEqualTo(checkedAt);
        assertThat(item.isArchived()).isTrue();

        item.restore(checkedAt.plusHours(2));
        assertThat(item.isArchived()).isFalse();
    }

    private static PlaceLibraryItem place(Set<ClosedDay> closedDays, boolean confirmed) {
        return PlaceLibraryItem.register(
                1L,
                "kakao-123",
                "안목 카페",
                PlaceCategory.CAFE,
                "음식점 > 카페",
                "033-123-4567",
                "강원특별자치도 강릉시 창해로 1",
                "강원특별자치도 강릉시 창해로 1",
                new BigDecimal("128.12345678"),
                new BigDecimal("37.12345678"),
                "https://place.map.kakao.com/123",
                "바다가 보이는 카페",
                closedDays,
                confirmed,
                NOW);
    }
}
