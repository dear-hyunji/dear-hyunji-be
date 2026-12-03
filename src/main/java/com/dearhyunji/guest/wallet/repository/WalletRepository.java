package com.dearhyunji.guest.wallet.repository;

import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.guest.wallet.domain.Wallet;

public interface WalletRepository extends JpaRepository<Wallet, Long> {

    Optional<Wallet> findByGuestProfileId(Long guestProfileId);

    // 차감·충전 전에 지갑 행을 잠근다(SELECT ... FOR UPDATE).
    // 동시에 100번 열어도 한 번에 하나씩 → 잔액 이중 차감 없음. 낙관적 락과 비교는 F-CRD-04에서 측정.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select w from Wallet w where w.guestProfileId = :guestProfileId")
    Optional<Wallet> findByGuestProfileIdForUpdate(@Param("guestProfileId") Long guestProfileId);
}
