package com.dearhyunji.planner.profile.service.port;

import java.util.List;
import java.util.Optional;

public interface PlannerProfileReader {

    Optional<PlannerProfileSnapshot> findByAccountId(long accountId);

    PlannerProfileSnapshot getByPlannerId(long plannerId);

    boolean isOnboarded(long accountId);

    /** 정산 배치처럼 플래너 전체를 도는 작업용. afterId보다 큰 ID를 오름차순으로 size개까지. */
    List<Long> findPlannerIdsAfter(long afterId, int size);
}
