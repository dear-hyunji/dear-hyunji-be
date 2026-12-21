package com.dearhyunji.planner.subscription.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.planner.subscription.domain.PlanType;
import com.dearhyunji.planner.subscription.domain.PlannerSubscription;
import com.dearhyunji.planner.subscription.repository.PlannerSubscriptionRepository;
import com.dearhyunji.planner.subscription.service.port.PlannerPlanReader;

/** 받은 제안서 목록의 프리미엄 표시처럼 여러 플래너의 요금제를 한 번에 볼 때 쓴다. */
@Component
public class PlannerPlanAdapter implements PlannerPlanReader {

    private final PlannerSubscriptionRepository subscriptionRepository;
    private final Clock clock;

    public PlannerPlanAdapter(PlannerSubscriptionRepository subscriptionRepository, Clock clock) {
        this.subscriptionRepository = subscriptionRepository;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, PlanType> currentPlans(Collection<Long> plannerIds) {
        if (plannerIds.isEmpty()) {
            return Map.of();
        }
        LocalDateTime now = LocalDateTime.now(clock);
        Map<Long, PlanType> plans = new HashMap<>();
        plannerIds.forEach(id -> plans.put(id, PlanType.BASIC));
        for (PlannerSubscription subscription : subscriptionRepository.findByPlannerIdIn(Set.copyOf(plannerIds))) {
            plans.put(subscription.getPlannerId(), subscription.effectivePlan(now));
        }
        return plans;
    }
}
