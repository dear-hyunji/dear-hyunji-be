package com.dearhyunji.planner.proposal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.ClosedDaysSource;
import com.dearhyunji.planner.library.domain.LibraryPlaceStatus;
import com.dearhyunji.planner.library.domain.OpeningHours;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.library.domain.PlaceVerificationStatus;
import com.dearhyunji.planner.library.service.port.OwnedPlaceSnapshot;

class ProposalValidatorOpeningHoursTest {

    @Test
    void 영업_시간_안은_통과하고_밖이면_요일과_시간을_알린다() {
        OwnedPlaceSnapshot place = place(Map.of(ClosedDay.MONDAY, OpeningHours.of("10:00", "21:00")));

        assertThat(ProposalValidator.hoursReason(place, ClosedDay.MONDAY, "10:00")).isNull();
        assertThat(ProposalValidator.hoursReason(place, ClosedDay.MONDAY, "20:59")).isNull();
        assertThat(ProposalValidator.hoursReason(place, ClosedDay.MONDAY, "09:30")).isEqualTo("영업 시간 밖(월 10:00~21:00)");
        assertThat(ProposalValidator.hoursReason(place, ClosedDay.MONDAY, "21:00")).isEqualTo("영업 시간 밖(월 10:00~21:00)");
    }

    @Test
    void 시간을_적지_않은_요일이나_장소함이_아닌_칸은_따지지_않는다() {
        OwnedPlaceSnapshot place = place(Map.of(ClosedDay.MONDAY, OpeningHours.of("10:00", "21:00")));

        assertThat(ProposalValidator.hoursReason(place, ClosedDay.TUESDAY, "03:00")).isNull();
        assertThat(ProposalValidator.hoursReason(null, ClosedDay.MONDAY, "03:00")).isNull();
        assertThat(ProposalValidator.hoursReason(place, ClosedDay.MONDAY, "아침")).isNull();
    }

    @Test
    void 자정을_넘기는_영업은_다음_날_새벽까지_연다() {
        OwnedPlaceSnapshot place = place(Map.of(
                ClosedDay.FRIDAY, OpeningHours.of("18:00", "02:00"),
                ClosedDay.SATURDAY, OpeningHours.of("18:00", "02:00"),
                ClosedDay.SUNDAY, OpeningHours.of("12:00", "20:00")));

        assertThat(ProposalValidator.hoursReason(place, ClosedDay.FRIDAY, "23:30")).isNull();
        assertThat(ProposalValidator.hoursReason(place, ClosedDay.FRIDAY, "01:00")).isEqualTo("영업 시간 밖(금 18:00~02:00)");
        assertThat(ProposalValidator.hoursReason(place, ClosedDay.SATURDAY, "01:00")).isNull();
        // 일요일 새벽 1시는 토요일 밤 영업이 이어지는 시간이다.
        assertThat(ProposalValidator.hoursReason(place, ClosedDay.SUNDAY, "01:00")).isNull();
        assertThat(ProposalValidator.hoursReason(place, ClosedDay.SUNDAY, "03:00")).isEqualTo("영업 시간 밖(일 12:00~20:00)");
    }

    private static OwnedPlaceSnapshot place(Map<ClosedDay, OpeningHours> hours) {
        return new OwnedPlaceSnapshot(1L, "k1", "장소", PlaceCategory.CAFE, "강원 강릉시 견소동 1", null,
                new BigDecimal("128.9"), new BigDecimal("37.7"), null, "https://place.map.kakao.com/1", Set.of(),
                ClosedDaysSource.PLANNER_CONFIRMED, null, LibraryPlaceStatus.OPEN,
                PlaceVerificationStatus.KAKAO_ONLY, null, hours);
    }
}
