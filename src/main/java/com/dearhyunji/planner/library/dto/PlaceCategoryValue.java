package com.dearhyunji.planner.library.dto;

import com.dearhyunji.planner.library.domain.PlaceCategory;

public final class PlaceCategoryValue {

    private PlaceCategoryValue() {
    }

    public static String from(PlaceCategory category) {
        return switch (category) {
            case RESTAURANT -> "식당";
            case CAFE -> "카페";
            case ACCOMMODATION -> "숙소";
            case ATTRACTION -> "볼거리";
            case ACTIVITY -> "즐길거리";
            case SHOPPING -> "쇼핑";
        };
    }

    public static PlaceCategory parse(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return switch (value) {
            case "식당", "RESTAURANT" -> PlaceCategory.RESTAURANT;
            case "카페", "CAFE" -> PlaceCategory.CAFE;
            case "숙소", "ACCOMMODATION" -> PlaceCategory.ACCOMMODATION;
            case "볼거리", "ATTRACTION" -> PlaceCategory.ATTRACTION;
            case "즐길거리", "ACTIVITY" -> PlaceCategory.ACTIVITY;
            case "쇼핑", "SHOPPING" -> PlaceCategory.SHOPPING;
            default -> throw new IllegalArgumentException("unsupported place category");
        };
    }
}
