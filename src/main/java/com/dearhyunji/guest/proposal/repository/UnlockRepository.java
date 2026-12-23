package com.dearhyunji.guest.proposal.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.guest.proposal.domain.Unlock;
import com.dearhyunji.guest.proposal.domain.UnlockScope;

public interface UnlockRepository extends JpaRepository<Unlock, Long> {

    Optional<Unlock> findByGuestProfileIdAndIdempotencyKey(Long guestProfileId, String idempotencyKey);

    boolean existsByGuestProfileIdAndProposalIdAndScope(Long guestProfileId, Long proposalId, UnlockScope scope);

    List<Unlock> findByGuestProfileIdAndProposalId(Long guestProfileId, Long proposalId);

    List<Unlock> findByGuestProfileIdAndProposalIdIn(Long guestProfileId, Collection<Long> proposalIds);

    List<Unlock> findByGuestProfileIdAndTripRequestIdOrderById(Long guestProfileId, Long tripRequestId);

    boolean existsByGuestProfileIdAndProposalSlotId(Long guestProfileId, Long proposalSlotId);

    @Query("""
            select coalesce(sum(u.priceSnapshot), 0) from Unlock u
            where u.guestProfileId = :guestProfileId and u.proposalId = :proposalId
              and u.scope = com.dearhyunji.guest.proposal.domain.UnlockScope.SLOT and u.id <= :upToId
            """)
    long sumSlotPriceUpTo(@Param("guestProfileId") Long guestProfileId, @Param("proposalId") Long proposalId,
            @Param("upToId") Long upToId);

    @Query("""
            select coalesce(sum(u.priceSnapshot), 0) from Unlock u
            where u.guestProfileId = :guestProfileId and u.proposalId = :proposalId and u.scope = :scope
            """)
    long sumPrice(@Param("guestProfileId") Long guestProfileId, @Param("proposalId") Long proposalId,
            @Param("scope") UnlockScope scope);

    @Query("""
            select u from Unlock u
            where u.guestProfileId = :guestProfileId and u.proposalId = :proposalId and u.priceSnapshot > 0
              and not exists (select r.id from WalletLedgerEntry r where r.reversalOfId = u.ledgerEntryId)
            order by u.id
            """)
    List<Unlock> findPaidUnlocks(@Param("guestProfileId") Long guestProfileId,
            @Param("proposalId") Long proposalId);

    @Query("""
            select u.proposalId, u.scope, count(u), coalesce(sum(u.priceSnapshot), 0) from Unlock u
            where u.guestProfileId = :guestProfileId and u.proposalId in :proposalIds
            group by u.proposalId, u.scope
            """)
    List<Object[]> summarizeByProposal(@Param("guestProfileId") Long guestProfileId,
            @Param("proposalIds") Collection<Long> proposalIds);

    @Query("""
            select u.proposalId, count(distinct u.guestProfileId) from Unlock u
            where u.proposalId in :proposalIds
            group by u.proposalId
            """)
    List<Object[]> countGuestsByProposal(@Param("proposalIds") Collection<Long> proposalIds);

    @Query("""
            select e, u from Unlock u
            join WalletLedgerEntry e on e.id = u.ledgerEntryId or e.reversalOfId = u.ledgerEntryId
            where u.plannerId = :plannerId
              and u.createdAt < :to
              and e.createdAt >= :from and e.createdAt < :to
              and e.id > :afterId
            order by e.id
            """)
    List<Object[]> findSettlementSources(@Param("plannerId") Long plannerId, @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to, @Param("afterId") Long afterId, Pageable pageable);

    @Query("""
            select u.tripRequestId, count(distinct u.proposalId) from Unlock u
            where u.guestProfileId = :guestProfileId and u.tripRequestId in :tripRequestIds
            group by u.tripRequestId
            """)
    List<Object[]> countUnlockedProposalsByTripRequest(@Param("guestProfileId") Long guestProfileId,
            @Param("tripRequestIds") Collection<Long> tripRequestIds);

    List<Unlock> findByGuestProfileIdOrderByIdDesc(Long guestProfileId);

    @Query("""
            select distinct u.proposalId from Unlock u
            where u.guestProfileId = :guestProfileId and u.priceSnapshot > 0
              and not exists (select r.id from WalletLedgerEntry r where r.reversalOfId = u.ledgerEntryId)
            """)
    List<Long> findPaidProposalIds(@Param("guestProfileId") Long guestProfileId);
}
