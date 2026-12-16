package com.dearhyunji.planner.proposal.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.planner.proposal.domain.ProposalSlot;

import jakarta.persistence.LockModeType;

public interface ProposalSlotRepository extends JpaRepository<ProposalSlot, Long> {

    List<ProposalSlot> findByProposalIdOrderByDayNoAscSortOrderAsc(Long proposalId);

    /** 내 일정 후보 칸. 제안서별로 묶어 쓰므로 제안서 안에서 Day·순서만 지키면 된다. */
    List<ProposalSlot> findByProposalIdInOrderByDayNoAscSortOrderAsc(Collection<Long> proposalIds);

    /**
     * 열람(Unlock)이 제안서 행을 잠근 뒤 읽는 가린 칸. 공유 잠금(MySQL FOR SHARE)으로 읽어야 한다.
     * REPEATABLE READ에서 일반 조회는 트랜잭션의 첫 읽기 시점 스냅샷을 보므로, 그 사이 다시 제출로 바뀐 칸 대신
     * 옛 칸을 볼 수 있다. 잠금 조회는 최신 커밋을 읽고 트랜잭션이 끝날 때까지 칸이 바뀌지 않게 막는다.
     * 같은 트랜잭션에서 칸 엔티티를 이 조회 전에 먼저 읽지 않는다. 영속성 컨텍스트에 이미 있는 엔티티는
     * 잠금만 걸리고 값은 먼저 읽은 옛 값 그대로 돌아온다.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("""
            select s from ProposalSlot s
            where s.proposalId = :proposalId and s.blind = true
            order by s.dayNo, s.sortOrder
            """)
    List<ProposalSlot> findBlindSlotsForShare(@Param("proposalId") Long proposalId);

    /** 받은 제안서 목록 카드의 칸 수·가린 칸 수·배지 수. 칸이 없는 제안서는 결과에 없다. */
    @Query("""
            select new com.dearhyunji.planner.proposal.repository.SlotStats(
                s.proposalId,
                count(s),
                sum(case when s.blind = true then 1 else 0 end),
                sum(case when s.badgeKind = com.dearhyunji.planner.proposal.domain.BadgeKind.PASS then 1 else 0 end),
                sum(case when s.badgeKind = com.dearhyunji.planner.proposal.domain.BadgeKind.CHECK then 1 else 0 end))
            from ProposalSlot s
            where s.proposalId in :proposalIds
            group by s.proposalId
            """)
    List<SlotStats> findSlotStats(@Param("proposalIds") Collection<Long> proposalIds);

    @Modifying(flushAutomatically = true)
    @Query("delete from ProposalSlot s where s.proposalId = :proposalId")
    int deleteByProposalId(@Param("proposalId") Long proposalId);
}
