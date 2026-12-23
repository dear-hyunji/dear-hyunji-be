package com.dearhyunji.planner.proposal.repository;

import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.planner.proposal.domain.ProposalSemanticState;

public interface ProposalSemanticStateRepository extends JpaRepository<ProposalSemanticState, Long> {
    Optional<ProposalSemanticState> findByPlannerIdAndTripRequestId(Long plannerId, Long tripRequestId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ProposalSemanticState s where s.plannerId = :plannerId and s.tripRequestId = :requestId")
    Optional<ProposalSemanticState> findForUpdate(@Param("plannerId") long plannerId,
            @Param("requestId") long requestId);
}
