package com.dearhyunji.planner.profile.repository;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.planner.profile.domain.PlannerProfile;

public interface PlannerProfileRepository extends JpaRepository<PlannerProfile, Long> {

    Optional<PlannerProfile> findByAccountId(Long accountId);

    boolean existsByAccountId(Long accountId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PlannerProfile p where p.accountId = :accountId")
    Optional<PlannerProfile> findByAccountIdForUpdate(@Param("accountId") Long accountId);

    @Query("select p.id from PlannerProfile p where p.id > :afterId order by p.id")
    List<Long> findIdsAfter(@Param("afterId") long afterId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PlannerProfile p where p.id = :plannerId")
    Optional<PlannerProfile> findByIdForUpdate(@Param("plannerId") Long plannerId);
}
