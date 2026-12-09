package com.dearhyunji.planner.library.service.port;

import com.dearhyunji.planner.library.client.KakaoPlaceSnapshot;

/**
 * 카카오 장소가 공공데이터상 영업 중인지 확인하는 Port (ADR-0005 §3·§8, ADR-0006).
 * 공급자와 매칭 알고리즘은 이 뒤에 숨기며, 외부·DB 장애도 예외 대신 UNAVAILABLE로 돌려준다.
 */
public interface BusinessStatusVerifier {

    BusinessVerification verify(KakaoPlaceSnapshot place);
}
