package com.dearhyunji.planner.subscription.service.port;

import java.util.Collection;
import java.util.Map;

import com.dearhyunji.planner.subscription.domain.PlanType;

public interface PlannerPlanReader {

    /** 플래너별 지금의 요금제. 요청한 ID는 모두 키로 들어가고, 구독이 없거나 끝났으면 BASIC. 쿼리 한 번으로 읽는다. */
    Map<Long, PlanType> currentPlans(Collection<Long> plannerIds);
}
