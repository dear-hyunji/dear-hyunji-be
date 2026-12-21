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

    /**
     * 이 의뢰서에 제출된 적 있는 제안서(SUBMITTED·LOCKED·EXPIRED) 전부의 칸. 도장으로 연 적 없는 제안서도 들어온다.
     * 공개 칸은 결제 없이 내 일정에 담을 수 있어야 해서 필요하다. 의뢰서 주인 확인은 MyPlan이 먼저 한다.
     * 기본 구현은 빈 목록(지금까지처럼 연 제안서만 후보). Proposal Owner가 구현한다.
     */
    default List<MyPlanSlot> getSubmittedSlotsOfTripRequest(long tripRequestId) {
        return List.of();
    }
}
