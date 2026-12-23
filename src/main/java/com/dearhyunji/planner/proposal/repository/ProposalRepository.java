package com.dearhyunji.planner.proposal.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.planner.proposal.domain.Proposal;
import com.dearhyunji.planner.proposal.domain.ProposalStatus;

public interface ProposalRepository extends JpaRepository<Proposal, Long> {

    /** 플래너가 활동 권역을 바꿨어도 이미 쓴 제안서를 찾도록 의뢰서 ID로 찾는다. 최신 것이 먼저다. */
    List<Proposal> findByPlannerIdAndTripRequestIdOrderByIdDesc(Long plannerId, Long tripRequestId);

    @Query("""
            select new com.dearhyunji.planner.proposal.repository.ProposalRef(p.id, p.tripRequestRegionId, p.regionId)
            from Proposal p
            where p.plannerId = :plannerId and p.tripRequestId = :tripRequestId
            order by p.id desc
            """)
    List<ProposalRef> findRefs(@Param("plannerId") Long plannerId, @Param("tripRequestId") Long tripRequestId);

    /** 임시저장·제출이 같은 제안서를 동시에 바꾸지 않도록 행을 잠근다. 열람(LOCKED 전환)도 같은 행을 잠근다. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Proposal p where p.id = :id")
    Optional<Proposal> findForUpdateById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Proposal p where p.tripRequestRegionId = :rowId and p.plannerId = :plannerId")
    Optional<Proposal> findForUpdateByRegionRowAndPlanner(
            @Param("rowId") Long tripRequestRegionId, @Param("plannerId") Long plannerId);

    /** 내 제안서 목록. idx_proposals_planner_status를 탄다. */
    @Query("""
            select p from Proposal p
            where p.plannerId = :plannerId and p.status <> com.dearhyunji.planner.proposal.domain.ProposalStatus.DRAFT
            order by p.submittedAt desc, p.id desc
            """)
    List<Proposal> findSubmittedByPlanner(@Param("plannerId") Long plannerId);

    /** 한 번도 제출하지 않은 작업본 목록. 최근 저장 순. idx_proposals_planner_status를 탄다. */
    @Query("""
            select p from Proposal p
            where p.plannerId = :plannerId and p.status = com.dearhyunji.planner.proposal.domain.ProposalStatus.DRAFT
            order by p.updatedAt desc, p.id desc
            """)
    List<Proposal> findDraftsByPlanner(@Param("plannerId") Long plannerId);

    long countByTripRequestIdAndStatusNot(Long tripRequestId, ProposalStatus status);

    /** 의뢰서별 제출된 제안서 수(임시저장 제외). 제출본이 없는 의뢰서는 결과에 없다. */
    @Query("""
            select p.tripRequestId, count(p) from Proposal p
            where p.tripRequestId in :tripRequestIds
              and p.status <> com.dearhyunji.planner.proposal.domain.ProposalStatus.DRAFT
            group by p.tripRequestId
            """)
    List<Object[]> countSubmittedByTripRequestIds(@Param("tripRequestIds") Collection<Long> tripRequestIds);

    /** 의뢰서별 제출된 제안서 [id, tripRequestId](임시저장 제외). 내 의뢰서 목록의 안 읽음 수 집계용. */
    @Query("""
            select p.id, p.tripRequestId from Proposal p
            where p.tripRequestId in :tripRequestIds
              and p.status <> com.dearhyunji.planner.proposal.domain.ProposalStatus.DRAFT
            """)
    List<Object[]> findSubmittedIdsByTripRequestIds(@Param("tripRequestIds") Collection<Long> tripRequestIds);

    /** 여행자가 받은 제안서 목록. idx_proposals_trip_request_status를 탄다. 정렬은 호출하는 쪽이 한다. */
    @Query("""
            select p from Proposal p
            where p.tripRequestId = :tripRequestId and p.status <> com.dearhyunji.planner.proposal.domain.ProposalStatus.DRAFT
            """)
    List<Proposal> findSubmittedByTripRequest(@Param("tripRequestId") Long tripRequestId);

    /**
     * 맞춤순 점수가 없는 옛 제안서에 점수를 한 번 채운다. 그사이 다시 제출해 점수가 생겼으면 덮지 않는다.
     * 엔티티를 고쳐 저장하면 모든 컬럼을 다시 써서 동시에 들어온 제출을 덮을 수 있어 이 컬럼만 조건부로 바꾼다.
     */
    @Modifying
    @Query("update Proposal p set p.fitScore = :fitScore where p.id = :id and p.fitScore is null")
    int fillFitScore(@Param("id") Long id, @Param("fitScore") int fitScore);

    /**
     * 의뢰서 수정 전에 들고 있을 임시저장. 플래너 saveDraft(findForUpdateById)와 같은 행 잠금으로 읽어,
     * 그쪽이 커밋할 때까지 기다렸다가 커밋된 내용을 받는다. 읽기만 하고 지우기는 바로 뒤의 일괄 삭제가 한다.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select p from Proposal p
            where p.tripRequestId = :tripRequestId and p.status = com.dearhyunji.planner.proposal.domain.ProposalStatus.DRAFT
            order by p.id
            """)
    List<Proposal> findDraftsForUpdateByTripRequestId(@Param("tripRequestId") Long tripRequestId);

    /**
     * 의뢰서 수정·삭제 트랜잭션에서 임시저장 제안서를 지운다. 임시저장에는 칸 행이 없다.
     * 호출자(TripRequest)의 영속성 컨텍스트를 비우지 않도록 clearAutomatically를 쓰지 않는다.
     */
    @Modifying(flushAutomatically = true)
    @Query("delete from Proposal p where p.tripRequestId = :tripRequestId and p.status = :status")
    int deleteByTripRequestIdAndStatus(
            @Param("tripRequestId") Long tripRequestId, @Param("status") ProposalStatus status);
}
