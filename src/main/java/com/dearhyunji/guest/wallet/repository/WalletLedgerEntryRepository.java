package com.dearhyunji.guest.wallet.repository;

import java.util.List;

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
}
