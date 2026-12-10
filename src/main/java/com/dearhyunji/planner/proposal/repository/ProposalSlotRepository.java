package com.dearhyunji.planner.proposal.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.planner.proposal.domain.ProposalSlot;

public interface ProposalSlotRepository extends JpaRepository<ProposalSlot, Long> {

    List<ProposalSlot> findByProposalIdOrderByDayNoAscSortOrderAsc(Long proposalId);

    List<ProposalSlot> findByProposalIdAndBlindTrueOrderByDayNoAscSortOrderAsc(Long proposalId);

    @Query("""
            select s.id from ProposalSlot s
            where s.proposalId = :proposalId and s.blind = true
            order by s.dayNo, s.sortOrder
            """)
    List<Long> findBlindSlotIds(@Param("proposalId") Long proposalId);

    @Modifying(flushAutomatically = true)
    @Query("delete from ProposalSlot s where s.proposalId = :proposalId")
    int deleteByProposalId(@Param("proposalId") Long proposalId);
}
