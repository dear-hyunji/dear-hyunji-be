package com.dearhyunji.planner.library.client;

import java.util.List;

public record KakaoPlaceSearchResult(
        List<KakaoPlaceSnapshot> items,
        int page,
        boolean isEnd
) {
    public KakaoPlaceSearchResult {
        items = List.copyOf(items);
    }
}
