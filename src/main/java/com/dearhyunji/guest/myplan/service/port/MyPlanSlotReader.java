package com.dearhyunji.guest.myplan.service.port;

import java.util.Collection;
import java.util.List;

/**
 * 내 일정 후보 칸 일괄 조회. 구현은 Proposal Owner(홍정현).
 */
public interface MyPlanSlotReader {

    /**
     * 제출된 적 있는 제안서(SUBMITTED·LOCKED·EXPIRED)의 칸을 제안서별 Day·순서대로 돌려준다.
     * 없거나 임시저장인 제안서가 하나라도 있으면 전체 404 NOT_FOUND다.
     */
    List<MyPlanSlot> getSubmittedSlots(Collection<Long> proposalIds);
}
