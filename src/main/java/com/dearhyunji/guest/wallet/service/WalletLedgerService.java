package com.dearhyunji.guest.wallet.service;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.domain.Wallet;
import com.dearhyunji.guest.wallet.domain.WalletErrorCode;
import com.dearhyunji.guest.wallet.domain.WalletLedgerEntry;
import com.dearhyunji.guest.wallet.repository.WalletLedgerEntryRepository;
import com.dearhyunji.guest.wallet.repository.WalletRepository;

// 지갑·원장 진입점. 잔액을 바꾸는 건 모두 여기를 거친다(충전 F-CRD-01, 열람 F-CRD-04).
@Service
public class WalletLedgerService {

    private final WalletRepository walletRepository;
    private final WalletLedgerEntryRepository ledgerRepository;
    private final Clock clock;

    public WalletLedgerService(WalletRepository walletRepository,
            WalletLedgerEntryRepository ledgerRepository,
            Clock clock) {
        this.walletRepository = walletRepository;
        this.ledgerRepository = ledgerRepository;
        this.clock = clock;
    }

    // DB 쓰기(openWallet·credit·spend·reverse)는 readOnly 아님.
    // 원장 INSERT + 지갑 잔액 UPDATE(변경 감지)가 같이 나가야 한다. readOnly면 flush가 안 돼서 잔액 UPDATE가 빠진다.
    // 둘이 같이 성공·실패해야 원장 합계 = 잔액이 유지된다.
    // FOR UPDATE 잠금은 트랜잭션 끝에 풀린다 → 잠금·잔액 확인·차감·원장 기록이 한 트랜잭션 안에 있어야 이중 차감이 없다.
    @Transactional
    public long openWallet(long guestProfileId) {
        return walletRepository.save(Wallet.open(guestProfileId, now())).getId();
    }

    // 잔액 조회만: readOnly
    @Transactional(readOnly = true)
    public WalletBalance balance(long guestProfileId) {
        Wallet wallet = walletRepository.findByGuestProfileId(guestProfileId)
                .orElseThrow(() -> new ApiException(WalletErrorCode.WALLET_NOT_FOUND));
        return toBalance(wallet);
    }

    // 충전·보너스 적립. paymentId는 결제 1건당 CHARGE·BONUS 각 1행만 되도록 DB UNIQUE와 짝.
    @Transactional
    public long credit(long guestProfileId, LedgerKind kind, long stamps, Long paymentId) {
        Wallet wallet = lockWallet(guestProfileId);
        return ledgerRepository.save(wallet.credit(kind, stamps, paymentId, now())).getId();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void lock(long guestProfileId) {
        lockWallet(guestProfileId);
    }

    @Transactional
    public SpendResult spend(long guestProfileId, LedgerKind kind, long stamps, Long unlockId) {
        Wallet wallet = lockWallet(guestProfileId);
        WalletLedgerEntry entry = ledgerRepository.save(wallet.spend(kind, stamps, unlockId, now()));
        return new SpendResult(entry.getId(), entry.getPaidSpent(), entry.getBonusSpent(), toBalance(wallet));
    }

    @Transactional
    public long reverse(long guestProfileId, long ledgerEntryId) {
        Wallet wallet = lockWallet(guestProfileId);
        WalletLedgerEntry original = ledgerRepository.findById(ledgerEntryId)
                .orElseThrow(() -> new ApiException(WalletErrorCode.LEDGER_ENTRY_NOT_FOUND));
        // 이미 정정했으면 409. 지갑을 잠근 뒤 확인하니까 동시에 두 번 와도 한 번만 통과.
        if (ledgerRepository.existsByReversalOfId(ledgerEntryId)) {
            throw new ApiException(WalletErrorCode.ALREADY_REVERSED);
        }
        return ledgerRepository.save(wallet.reverse(original, now())).getId();
    }

    private Wallet lockWallet(long guestProfileId) {
        return walletRepository.findByGuestProfileIdForUpdate(guestProfileId)
                .orElseThrow(() -> new ApiException(WalletErrorCode.WALLET_NOT_FOUND));
    }

    private static WalletBalance toBalance(Wallet wallet) {
        return new WalletBalance(wallet.getPaidBalance(), wallet.getBonusBalance());
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
