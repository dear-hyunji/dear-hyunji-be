package com.dearhyunji.planner.subscription.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dearhyunji.planner.subscription.domain.PlannerSubscription;

public interface PlannerSubscriptionRepository extends JpaRepository<PlannerSubscription, Long> {

    Optional<PlannerSubscription> findByPlannerId(Long plannerId);
}
