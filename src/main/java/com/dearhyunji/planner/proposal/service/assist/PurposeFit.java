package com.dearhyunji.planner.proposal.service.assist;

import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.dearhyunji.guest.triprequest.domain.TripPurpose;
import com.dearhyunji.planner.library.domain.PlaceCategory;

/**
 * 여행 목적과 장소 분류가 얼마나 맞는지 코드로 매긴다. LLM에 넘길 후보를 줄이고, LLM이 실패하면 이 점수로 대신 추천한다.
 * 목적 순위가 높을수록 점수가 크다(목적 n개 중 1순위 n점, 마지막 순위 1점).
 */
final class PurposeFit {

    private PurposeFit() {
    }

    static Set<PlaceCategory> categories(TripPurpose purpose) {
        return switch (purpose) {
            case SIGHTSEEING -> EnumSet.of(PlaceCategory.ATTRACTION);
            case FANDOM -> EnumSet.of(PlaceCategory.ATTRACTION, PlaceCategory.SHOPPING);
            case SHOPPING -> EnumSet.of(PlaceCategory.SHOPPING);
            case FAMILY -> EnumSet.of(PlaceCategory.RESTAURANT, PlaceCategory.ATTRACTION);
            case HEALING -> EnumSet.of(PlaceCategory.CAFE, PlaceCategory.ATTRACTION);
            case DATE -> EnumSet.of(PlaceCategory.CAFE, PlaceCategory.RESTAURANT, PlaceCategory.ATTRACTION);
            case FOOD -> EnumSet.of(PlaceCategory.RESTAURANT, PlaceCategory.CAFE);
            case HOCANCE -> EnumSet.of(PlaceCategory.ACCOMMODATION);
            case ACTIVITY -> EnumSet.of(PlaceCategory.ACTIVITY);
        };
    }

    static int score(List<TripPurpose> purposes, PlaceCategory category) {
        int score = 0;
        for (int i = 0; i < purposes.size(); i++) {
            if (categories(purposes.get(i)).contains(category)) {
                score += purposes.size() - i;
            }
        }
        return score;
    }

    /** 이 분류와 맞는 가장 높은 순위의 목적(0부터 센 순위와 함께). */
    static Optional<Ranked> bestPurpose(List<TripPurpose> purposes, PlaceCategory category) {
        for (int i = 0; i < purposes.size(); i++) {
            if (categories(purposes.get(i)).contains(category)) {
                return Optional.of(new Ranked(purposes.get(i), i));
            }
        }
        return Optional.empty();
    }

    record Ranked(TripPurpose purpose, int index) {
    }
}
