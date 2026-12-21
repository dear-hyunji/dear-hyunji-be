package com.dearhyunji.planner.library.service.port;

import com.dearhyunji.planner.library.client.KakaoPlaceSnapshot;

public interface PlaceSelectionVerifier {

    KakaoPlaceSnapshot verify(String placeToken);
}
