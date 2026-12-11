package com.dearhyunji.planner.proposal.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.planner.proposal.domain.ProposalRead;

public interface ProposalReadRepository extends JpaRepository<ProposalRead, ProposalRead.Key> {

    @Query("""
            select r.proposalId from ProposalRead r
            where r.guestProfileId = :guestProfileId and r.proposalId in :proposalIds
            """)
    List<Long> findReadProposalIds(@Param("guestProfileId") Long guestProfileId,
            @Param("proposalIds") Collection<Long> proposalIds);
}
