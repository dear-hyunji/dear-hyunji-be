package com.dearhyunji.guest.myplan.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dearhyunji.guest.myplan.domain.MyPlanOptimizeUse;

public interface MyPlanOptimizeUseRepository extends JpaRepository<MyPlanOptimizeUse, Long> {

    long countByGuestProfileIdAndTripRequestId(Long guestProfileId, Long tripRequestId);

    Optional<MyPlanOptimizeUse> findByGuestProfileIdAndIdempotencyKey(Long guestProfileId, String idempotencyKey);
}
