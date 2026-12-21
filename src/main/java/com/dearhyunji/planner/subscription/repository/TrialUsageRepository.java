package com.dearhyunji.planner.subscription.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dearhyunji.planner.subscription.domain.TrialUsage;

public interface TrialUsageRepository extends JpaRepository<TrialUsage, String> {
}
