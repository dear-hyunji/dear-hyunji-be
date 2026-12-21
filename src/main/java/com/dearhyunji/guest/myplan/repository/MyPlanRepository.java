package com.dearhyunji.guest.myplan.repository;

import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.guest.myplan.domain.MyPlan;

public interface MyPlanRepository extends JpaRepository<MyPlan, Long> {

    Optional<MyPlan> findByGuestProfileIdAndTripRequestId(Long guestProfileId, Long tripRequestId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from MyPlan p where p.guestProfileId = :guestProfileId and p.tripRequestId = :tripRequestId")
    Optional<MyPlan> findForUpdate(@Param("guestProfileId") Long guestProfileId,
            @Param("tripRequestId") Long tripRequestId);
}
