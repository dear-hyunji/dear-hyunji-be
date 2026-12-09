package com.dearhyunji.planner.businessstatus.domain;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.dearhyunji.planner.library.domain.PlaceCategory;

/**
 * 조회 대상 인허가 업종 (ADR-0006 1절). 값은 place_library_items.public_data_source에 그대로 저장한다.
 * 식당·카페는 음식 업종 4개를 함께 후보로 찾는다(카페가 일반음식점으로, 빵집이 음식점으로 잡히는 경우가 흔함).
 */
public enum PublicBusinessSource {
    GENERAL_RESTAURANT("LOCALDATA_GENERAL_RESTAURANT", Kind.FOOD),
    TOURIST_RESTAURANT("LOCALDATA_TOURIST_RESTAURANT", Kind.FOOD),
    REST_RESTAURANT("LOCALDATA_REST_RESTAURANT", Kind.FOOD),
    BAKERY("LOCALDATA_BAKERY", Kind.FOOD),
    LODGING("LOCALDATA_LODGING", Kind.LODGING),
    TOURIST_LODGING("LOCALDATA_TOURIST_LODGING", Kind.LODGING),
    FOREIGN_HOMESTAY("LOCALDATA_FOREIGN_HOMESTAY", Kind.LODGING);

    private enum Kind {
        FOOD(EnumSet.of(PlaceCategory.RESTAURANT, PlaceCategory.CAFE)),
        LODGING(EnumSet.of(PlaceCategory.ACCOMMODATION));

        private final Set<PlaceCategory> categories;

        Kind(Set<PlaceCategory> categories) {
            this.categories = categories;
        }
    }

    private final String value;
    private final Kind kind;

    PublicBusinessSource(String value, Kind kind) {
        this.value = value;
        this.kind = kind;
    }

    public String value() {
        return value;
    }

    /** 볼거리·즐길거리·쇼핑은 빈 목록이다. 조회하지 않고 NO_MATCH로 끝낸다. */
    public static List<String> valuesFor(PlaceCategory category) {
        return Arrays.stream(values())
                .filter(source -> source.kind.categories.contains(category))
                .map(PublicBusinessSource::value)
                .toList();
    }
}
