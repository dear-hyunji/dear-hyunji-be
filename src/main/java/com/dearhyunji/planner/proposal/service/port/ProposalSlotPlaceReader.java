package com.dearhyunji.planner.proposal.service.port;

import java.util.List;

/**
 * Unlock·MyPlan이 열람 권한을 확인한 칸의 장소 내용을 일괄로 받는다(ADR-0005 8절).
 * 권한 확인은 Consumer 책임이다. 이 Port는 권한을 보지 않고 제출 당시 snapshot만 돌려준다.
 */
public interface ProposalSlotPlaceReader {

    /**
     * 요청 순서대로(중복 허용) 제출된 칸의 장소 snapshot을 돌려준다. 플래너 내부 메모는 없다.
     * 하나라도 없는 칸이면 전체가 404 NOT_FOUND다. 칸별 반복 호출 대신 한 번에 부른다.
     */
    List<SlotPlace> getSlotPlaces(List<Long> slotIds);
}
