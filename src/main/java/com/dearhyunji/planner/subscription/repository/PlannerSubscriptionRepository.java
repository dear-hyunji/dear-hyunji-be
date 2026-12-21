package com.dearhyunji.planner.subscription.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import com.dearhyunji.planner.subscription.domain.PlannerSubscription;
import com.dearhyunji.planner.subscription.domain.SubscriptionStatus;

public interface PlannerSubscriptionRepository extends JpaRepository<PlannerSubscription, Long> {

    Optional<PlannerSubscription> findByPlannerId(Long plannerId);

    List<PlannerSubscription> findByPlannerIdIn(Collection<Long> plannerIds);

    /** 결제·자동 갱신 변경·배치가 같은 구독 행을 동시에 바꾸지 않도록 행을 잠근다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from PlannerSubscription s where s.plannerId = :plannerId")
    Optional<PlannerSubscription> findForUpdateByPlannerId(@Param("plannerId") Long plannerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from PlannerSubscription s where s.id = :id")
    Optional<PlannerSubscription> findForUpdateById(@Param("id") Long id);

    /** 기간이 끝난 행. idx_planner_subscriptions_period_end (status, period_end_at, id)를 탄다. */
    @Query("""
            select s.id from PlannerSubscription s
            where s.status in :statuses
              and s.periodEndAt <= :now
            order by s.periodEndAt, s.id
            """)
    List<Long> findDueIds(
            @Param("statuses") Collection<SubscriptionStatus> statuses,
            @Param("now") LocalDateTime now,
            Pageable pageable);
}
