package com.dearhyunji.planner.library.service;

import java.util.List;

import com.dearhyunji.planner.library.client.KakaoPlaceSnapshot;

public record PlaceSearchSnapshot(
        List<Item> items,
        int page,
        boolean isEnd
) {
    public PlaceSearchSnapshot {
        items = List.copyOf(items);
    }

    public record Item(KakaoPlaceSnapshot place, String placeToken) {
    }
}
