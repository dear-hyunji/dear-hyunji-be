package com.dearhyunji.planner.proposal.service.assist;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.dearhyunji.guest.triprequest.domain.Transport;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.proposal.domain.DraftContent;
import com.dearhyunji.planner.proposal.domain.SlotSource;
import com.dearhyunji.planner.proposal.dto.RouteResultResponse;
import com.dearhyunji.planner.proposal.service.assist.RouteEstimator.Mode;

class RouteEstimatorTest {

    // 위도 0.001도 ≈ 111m. 경도는 강릉 위도에서 0.001도 ≈ 88m.
    private static final double LAT = 37.75;
    private static final double LNG = 128.90;

    @Test
    void 가까우면_도보_멀면_빼지_않은_수단을_자차_대중교통_렌터카_택시_순으로_고른다() {
        assertThat(RouteEstimator.choose(1_000, Set.of())).isEqualTo(Mode.WALK);
        assertThat(RouteEstimator.choose(5_000, Set.of())).isEqualTo(Mode.OWN_CAR);
        // 자차만 빼면 렌터카가 아니라 대중교통이다.
        assertThat(RouteEstimator.choose(5_000, Set.of(Transport.OWN_CAR))).isEqualTo(Mode.PUBLIC_TRANSIT);
        assertThat(RouteEstimator.choose(10_000, Set.of(Transport.OWN_CAR))).isEqualTo(Mode.PUBLIC_TRANSIT);
        assertThat(RouteEstimator.choose(5_000, Set.of(Transport.OWN_CAR, Transport.PUBLIC_TRANSIT)))
                .isEqualTo(Mode.RENTAL_CAR);
        assertThat(RouteEstimator.choose(5_000, Set.of(Transport.OWN_CAR, Transport.RENTAL_CAR)))
                .isEqualTo(Mode.PUBLIC_TRANSIT);
        assertThat(RouteEstimator.choose(5_000, Set.of(Transport.OWN_CAR, Transport.RENTAL_CAR,
                Transport.PUBLIC_TRANSIT))).isEqualTo(Mode.TAXI);
        // 탈것을 모두 뺐으면 도보 거리까지만 걷고, 그보다 멀면 고를 수단이 없다. 도보를 빼면 가까워도 탈것을 쓴다.
        Set<Transport> noVehicle = Set.of(Transport.OWN_CAR, Transport.RENTAL_CAR, Transport.PUBLIC_TRANSIT,
                Transport.TAXI);
        assertThat(RouteEstimator.choose(1_000, noVehicle)).isEqualTo(Mode.WALK);
        assertThat(RouteEstimator.choose(5_000, noVehicle)).isNull();
        assertThat(RouteEstimator.choose(500, Set.of(Transport.WALK))).isEqualTo(Mode.OWN_CAR);
        assertThat(RouteEstimator.choose(500, Set.of(Transport.WALK, Transport.OWN_CAR, Transport.RENTAL_CAR,
                Transport.PUBLIC_TRANSIT, Transport.TAXI))).isNull();
    }

    @Test
    void 시간은_평균_속도와_타고_내리는_시간으로_올림하고_거리는_읽기_쉽게_줄인다() {
        assertThat(RouteEstimator.minutes(750, Mode.WALK)).isEqualTo(10);
        assertThat(RouteEstimator.minutes(6_000, Mode.OWN_CAR)).isEqualTo(15);
        assertThat(RouteEstimator.minutes(6_000, Mode.PUBLIC_TRANSIT)).isEqualTo(32);
        assertThat(RouteEstimator.minutes(0, Mode.WALK)).isEqualTo(1);

        assertThat(RouteEstimator.distance(20)).isEqualTo("100m");
        assertThat(RouteEstimator.distance(740)).isEqualTo("700m");
        assertThat(RouteEstimator.distance(6_000)).isEqualTo("6km");
        assertThat(RouteEstimator.distance(6_240)).isEqualTo("6.2km");
        assertThat(RouteEstimator.distance(23_600)).isEqualTo("24km");

        assertThat(RouteEstimator.duration(45)).isEqualTo("45분");
        assertThat(RouteEstimator.duration(60)).isEqualTo("1시간");
        assertThat(RouteEstimator.duration(75)).isEqualTo("1시간 15분");
    }

    @Test
    void Day마다_칸_순서대로_이동을_내고_뺀_수단과_계산_기준을_안내한다() {
        DraftContent content = new DraftContent(0, List.of(
                new DraftContent.Day(1, LocalDate.of(2027, 1, 4), List.of(
                        item("a", LAT, LNG),
                        item("b", LAT + 0.005, LNG),      // 약 556m 직선 → 도로 723m: 도보
                        item("c", LAT + 0.05, LNG))),     // 약 5km 직선 → 도로 6.5km: 자차 빼서 대중교통
                new DraftContent.Day(2, LocalDate.of(2027, 1, 5), List.of(item("d", LAT, LNG)))));

        List<RouteResultResponse> routes = RouteEstimator.estimate(content,
                Set.of(Transport.OWN_CAR, Transport.RENTAL_CAR, Transport.FLIGHT));

        assertThat(routes).hasSize(2);
        assertThat(routes.get(0).day()).isEqualTo(1);
        assertThat(routes.get(0).legs()).containsExactly("도보 10분 · 700m", "대중교통 35분 · 6.5km");
        assertThat(routes.get(0).note())
                .isEqualTo("자차·렌터카 제외 조건에 맞춰 도보·대중교통 기준으로 추정했어요. 직선거리로 계산해 실제 길과 다를 수 있어요.");
        assertThat(routes.get(1).legs()).isEmpty();
        assertThat(routes.get(1).note()).isEqualTo("장소가 2곳 이상이면 이동 시간을 계산해요.");
    }

    @Test
    void 좌표가_없는_칸은_위치_확인_필요로_표시한다() {
        DraftContent content = new DraftContent(0, List.of(new DraftContent.Day(1, LocalDate.of(2027, 1, 4),
                List.of(item("a", LAT, LNG), itemWithoutPlace("b")))));

        assertThat(RouteEstimator.estimate(content, Set.of()).getFirst().legs()).containsExactly("위치 확인 필요");
    }

    private static DraftContent.Item item(String id, double lat, double lng) {
        DraftContent.Place place = new DraftContent.Place("k-" + id, id, PlaceCategory.CAFE, null, "주소", null,
                BigDecimal.valueOf(lng), BigDecimal.valueOf(lat), "https://place.map.kakao.com/1");
        return new DraftContent.Item(id, SlotSource.LIBRARY, 1L, place, Set.of(), true, null, "10:00", null, "",
                false, false, 0, "", "");
    }

    private static DraftContent.Item itemWithoutPlace(String id) {
        return new DraftContent.Item(id, SlotSource.LIBRARY, 1L, null, Set.of(), true, null, "10:00", null, "",
                false, false, 0, "", "");
    }
}
