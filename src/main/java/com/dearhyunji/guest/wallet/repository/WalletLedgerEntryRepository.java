package com.dearhyunji.guest.wallet.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.guest.wallet.domain.WalletLedgerEntry;

public interface WalletLedgerEntryRepository extends JpaRepository<WalletLedgerEntry, Long> {

    boolean existsByReversalOfId(Long reversalOfId);

    List<WalletLedgerEntry> findByWalletIdOrderByIdAsc(Long walletId);

    // 원장 합계. 잔액과 비교하는 정합성 검증(diff 0)에 쓴다.
    @Query("""
            select coalesce(sum(e.paidDelta), 0), coalesce(sum(e.bonusDelta), 0)
            from WalletLedgerEntry e
            where e.walletId = :walletId
            """)
    List<Object[]> sumDeltas(@Param("walletId") Long walletId);

    @Query("""
            select e from WalletLedgerEntry e
            where e.walletId = :walletId
            order by e.createdAt desc, e.id desc
            """)
    List<WalletLedgerEntry> findLatest(@Param("walletId") Long walletId, Pageable pageable);

    @Query("""
            select e from WalletLedgerEntry e
            where e.walletId = :walletId
              and (e.createdAt < :createdAt or (e.createdAt = :createdAt and e.id < :id))
            order by e.createdAt desc, e.id desc
            """)
    List<WalletLedgerEntry> findLatestBefore(@Param("walletId") Long walletId,
            @Param("createdAt") LocalDateTime createdAt, @Param("id") Long id, Pageable pageable);

    @Query(value = "select id, amount_won from payments where id in (:paymentIds)", nativeQuery = true)
    List<Object[]> findPaymentAmounts(@Param("paymentIds") Collection<Long> paymentIds);
}
