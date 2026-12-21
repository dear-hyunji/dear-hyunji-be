package com.dearhyunji.planner.library.service.port;

import java.util.List;

/**
 * Proposal이 제안서 칸에 장소함 장소를 넣을 때 쓰는 조회 Port (ADR 0005 §8).
 * Proposal은 PlaceLibrary Entity·Repository 대신 이 Port만 사용한다.
 */
public interface OwnedPlaceReader {

    /**
     * 요청 순서대로 장소 snapshot을 돌려준다. 같은 ID를 여러 번 요청하면 그 자리마다 같은 snapshot을 넣는다.
     * 하나라도 다른 플래너 소유·보관 해제·없는 장소면 전체를 404 LIBRARY_PLACE_NOT_FOUND로 실패시킨다.
     * 플래너 내부 메모는 포함하지 않는다.
     */
    List<OwnedPlaceSnapshot> getOwnedActivePlaces(long plannerId, List<Long> libraryPlaceIds);
}
