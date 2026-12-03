package com.dearhyunji.planner.subscription.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dearhyunji.planner.subscription.domain.PlanType;
import com.dearhyunji.planner.subscription.domain.SubscriptionProduct;

public interface SubscriptionProductRepository extends JpaRepository<SubscriptionProduct, PlanType> {
}
