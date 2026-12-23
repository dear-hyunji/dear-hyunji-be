package com.dearhyunji.guest.myplan.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dearhyunji.guest.myplan.domain.MyPlanOptimizeUse;

public interface MyPlanOptimizeUseRepository extends JpaRepository<MyPlanOptimizeUse, Long> {

    /** 무료 횟수에 세는 기록(AI가 순서를 바꿔 짠 것)만 센다. */
    long countByGuestProfileIdAndTripRequestIdAndCountedTrue(Long guestProfileId, Long tripRequestId);

    Optional<MyPlanOptimizeUse> findByGuestProfileIdAndIdempotencyKey(Long guestProfileId, String idempotencyKey);
}
