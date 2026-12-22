package com.dearhyunji.planner.proposal.service.assist;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

import com.dearhyunji.guest.triprequest.domain.TripPurpose;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.proposal.service.assist.FitScorer.SlotFact;

class FitScorerTest {

    final FitScorer scorer = new FitScorer((system, data) -> Optional.empty(), JsonMapper.builder().build(),
            Clock.systemUTC());

    @Test
    void 코드_점수는_목적_30_대응_20_빈_Day_없음_10이다() {
        List<TripPurpose> food = List.of(TripPurpose.FOOD);

        // 모든 칸이 목적과 맞고, 어긋날 수 있는 칸이 없고, Day가 다 찼다.
        assertThat(FitScorer.codeScore(food, 2, List.of(
                slot(1, PlaceCategory.RESTAURANT), slot(2, PlaceCategory.CAFE)))).isEqualTo(60);
        // 칸 절반만 목적과 맞다: 15 + 20 + 10.
        assertThat(FitScorer.codeScore(food, 2, List.of(
                slot(1, PlaceCategory.RESTAURANT), slot(2, PlaceCategory.SHOPPING)))).isEqualTo(45);
        // AI가 어긋날 수 있다고 본 칸 두 개 중 하나만 대응을 적었다: 30 + 10 + 10.
        assertThat(FitScorer.codeScore(food, 2, List.of(
                new SlotFact(1, PlaceCategory.RESTAURANT, true, true),
                new SlotFact(2, PlaceCategory.RESTAURANT, true, false)))).isEqualTo(50);
        // 3일 중 하루가 비었다: 30 + 20 + 6.67.
        assertThat(FitScorer.codeScore(food, 3, List.of(
                slot(1, PlaceCategory.RESTAURANT), slot(2, PlaceCategory.CAFE)))).isEqualTo(57);
        assertThat(FitScorer.codeScore(food, 2, List.of())).isZero();
    }

    @Test
    void 목적_순위가_높을수록_비중이_커서_1순위를_빼면_다른_목적만으로는_목적_점수를_다_받지_못한다() {
        // 쇼핑·먹거리·호캉스·액티비티 → 비중 0.4·0.3·0.2·0.1
        List<TripPurpose> purposes = List.of(TripPurpose.SHOPPING, TripPurpose.FOOD, TripPurpose.HOCANCE,
                TripPurpose.ACTIVITY);
        List<SlotFact> foodOnly = List.of(slot(1, PlaceCategory.RESTAURANT), slot(1, PlaceCategory.RESTAURANT),
                slot(1, PlaceCategory.CAFE), slot(2, PlaceCategory.RESTAURANT), slot(2, PlaceCategory.RESTAURANT),
                slot(2, PlaceCategory.RESTAURANT));
        List<SlotFact> foodAndMall = List.of(slot(1, PlaceCategory.SHOPPING), slot(1, PlaceCategory.RESTAURANT),
                slot(1, PlaceCategory.RESTAURANT), slot(2, PlaceCategory.RESTAURANT), slot(2, PlaceCategory.RESTAURANT),
                slot(2, PlaceCategory.RESTAURANT));
        List<SlotFact> balanced = List.of(slot(1, PlaceCategory.SHOPPING), slot(1, PlaceCategory.SHOPPING),
                slot(1, PlaceCategory.RESTAURANT), slot(2, PlaceCategory.SHOPPING), slot(2, PlaceCategory.RESTAURANT),
                slot(2, PlaceCategory.ACCOMMODATION));
        List<SlotFact> mallOnly = List.of(slot(1, PlaceCategory.SHOPPING), slot(2, PlaceCategory.SHOPPING));

        // 먹거리만: 목적 0.3×30 = 9 → 9 + 20 + 10
        assertThat(FitScorer.codeScore(purposes, 2, foodOnly)).isEqualTo(39);
        // 쇼핑 1칸 추가: (1/6 + 0.3)×30 = 14 → 44
        assertThat(FitScorer.codeScore(purposes, 2, foodAndMall)).isEqualTo(44);
        // 쇼핑 절반·먹거리·숙소: (0.4 + 0.3 + 1/6)×30 = 26 → 56
        assertThat(FitScorer.codeScore(purposes, 2, balanced)).isEqualTo(56);
        // 쇼핑만: 0.4×30 = 12 → 42. 1순위만 채워도 나머지 목적 몫은 받지 못한다.
        assertThat(FitScorer.codeScore(purposes, 2, mallOnly)).isEqualTo(42);
    }

    @Test
    void AI_점수가_없으면_중간값_20을_넣고_구간은_10점_단위다() {
        assertThat(FitScorer.combine(45, OptionalInt.of(30))).isEqualTo(75);
        assertThat(FitScorer.combine(45, OptionalInt.empty())).isEqualTo(65);
        assertThat(FitScorer.combine(60, OptionalInt.empty())).isEqualTo(80);
        assertThat(FitScorer.combine(30, OptionalInt.empty())).isEqualTo(50);
        // AI가 실패한 제안서가 AI에게 낮은 점수를 받은 같은 코드 점수의 제안서보다 위로 가지 않는다.
        assertThat(FitScorer.combine(60, OptionalInt.empty())).isLessThan(FitScorer.combine(60, OptionalInt.of(27)));

        assertThat(FitScorer.grade(100)).isEqualTo(10);
        assertThat(FitScorer.grade(99)).isEqualTo(9);
        assertThat(FitScorer.grade(90)).isEqualTo(9);
        assertThat(FitScorer.grade(9)).isZero();
    }

    @Test
    void AI_답은_0에서_40_사이_정수만_받고_나머지는_버린다() {
        assertThat(scorer.parse(Optional.of("{\"score\":40}"))).hasValue(40);
        assertThat(scorer.parse(Optional.of("{\"score\":0}"))).hasValue(0);

        assertThat(scorer.parse(Optional.of("{\"score\":100}"))).isEmpty();
        assertThat(scorer.parse(Optional.of("{\"score\":41}"))).isEmpty();
        assertThat(scorer.parse(Optional.of("{\"score\":-1}"))).isEmpty();
        assertThat(scorer.parse(Optional.of("{\"score\":12.5}"))).isEmpty();
        assertThat(scorer.parse(Optional.of("{\"score\":\"40\"}"))).isEmpty();
        assertThat(scorer.parse(Optional.of("{\"points\":30}"))).isEmpty();
        assertThat(scorer.parse(Optional.of("이 제안서는 100점"))).isEmpty();
        assertThat(scorer.parse(Optional.empty())).isEmpty();
    }

    static SlotFact slot(int day, PlaceCategory category) {
        return new SlotFact(day, category, false, false);
    }
}
