package com.dearhyunji.planner.library.service;

import org.springframework.stereotype.Service;

import com.dearhyunji.planner.library.client.KakaoLocalClient;
import com.dearhyunji.planner.library.client.KakaoPlaceSearchResult;
import com.dearhyunji.planner.library.token.PlaceTokenCodec;

@Service
public class PlaceSearchService {

    private final KakaoLocalClient kakaoLocalClient;
    private final PlaceTokenCodec placeTokenCodec;

    public PlaceSearchService(KakaoLocalClient kakaoLocalClient, PlaceTokenCodec placeTokenCodec) {
        this.kakaoLocalClient = kakaoLocalClient;
        this.placeTokenCodec = placeTokenCodec;
    }

    public PlaceSearchSnapshot search(String query, int page, int size) {
        KakaoPlaceSearchResult result = kakaoLocalClient.search(query, page, size);
        return new PlaceSearchSnapshot(
                result.items().stream()
                        .map(place -> new PlaceSearchSnapshot.Item(place, placeTokenCodec.issue(place)))
                        .toList(),
                result.page(),
                result.isEnd());
    }
}
