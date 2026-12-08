package com.dearhyunji.guest.proposal.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.guest.proposal.domain.Unlock;
import com.dearhyunji.guest.proposal.domain.UnlockScope;

public interface UnlockRepository extends JpaRepository<Unlock, Long> {

    Optional<Unlock> findByGuestProfileIdAndIdempotencyKey(Long guestProfileId, String idempotencyKey);

    boolean existsByGuestProfileIdAndProposalIdAndScope(Long guestProfileId, Long proposalId, UnlockScope scope);

    List<Unlock> findByGuestProfileIdAndProposalId(Long guestProfileId, Long proposalId);

    @Query("""
            select coalesce(sum(u.priceSnapshot), 0) from Unlock u
            where u.guestProfileId = :guestProfileId and u.proposalId = :proposalId and u.scope = :scope
            """)
    long sumPrice(@Param("guestProfileId") Long guestProfileId, @Param("proposalId") Long proposalId,
            @Param("scope") UnlockScope scope);
}
