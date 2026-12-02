package com.dearhyunji.guest.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.domain.WalletErrorCode;
import com.dearhyunji.guest.wallet.domain.WalletLedgerEntry;
import com.dearhyunji.guest.wallet.repository.WalletLedgerEntryRepository;
import com.dearhyunji.guest.wallet.repository.WalletRepository;
import com.dearhyunji.guest.wallet.service.SpendResult;
import com.dearhyunji.guest.wallet.service.WalletBalance;
import com.dearhyunji.guest.wallet.service.WalletLedgerService;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
class WalletLedgerServiceTest {

    @Autowired
    WalletLedgerService walletLedgerService;

    @Autowired
    WalletRepository walletRepository;

    @Autowired
    WalletLedgerEntryRepository ledgerRepository;

    @Autowired
    GuestFixture guestFixture;

    @Test
    void newGuestHasEmptyWallet() {
        long guest = guestFixture.guestProfile("wallet-empty");

        assertThat(walletLedgerService.balance(guest)).isEqualTo(new WalletBalance(0, 0));
    }

    @Test
    void spendAndReverseRestoreTheSameSources() {
        long guest = guestFixture.guestProfile("wallet-reverse");
        walletLedgerService.credit(guest, LedgerKind.CHARGE, 10, 1001L);
        walletLedgerService.credit(guest, LedgerKind.BONUS, 2, 1001L);

        SpendResult spent = walletLedgerService.spend(guest, LedgerKind.UNLOCK_ALL, 5, 77L);
        assertThat(spent.bonusSpent()).isEqualTo(2);
        assertThat(spent.paidSpent()).isEqualTo(3);
        assertThat(spent.balanceAfter()).isEqualTo(new WalletBalance(7, 0));

        long reversalId = walletLedgerService.reverse(guest, spent.ledgerEntryId());
        WalletLedgerEntry reversal = ledgerRepository.findById(reversalId).orElseThrow();
        assertThat(reversal.getKind()).isEqualTo(LedgerKind.REVERSAL);
        assertThat(reversal.getPaidDelta()).isEqualTo(3);
        assertThat(reversal.getBonusDelta()).isEqualTo(2);
        assertThat(walletLedgerService.balance(guest)).isEqualTo(new WalletBalance(10, 2));
    }

    @Test
    void entryCanBeReversedOnlyOnce() {
        long guest = guestFixture.guestProfile("wallet-reverse-once");
        walletLedgerService.credit(guest, LedgerKind.CHARGE, 5, 1002L);
        SpendResult spent = walletLedgerService.spend(guest, LedgerKind.UNLOCK_SLOT, 1, 78L);
        walletLedgerService.reverse(guest, spent.ledgerEntryId());

        assertThatThrownBy(() -> walletLedgerService.reverse(guest, spent.ledgerEntryId()))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(WalletErrorCode.ALREADY_REVERSED));
        assertThat(walletLedgerService.balance(guest).total()).isEqualTo(5);
    }

    @Test
    void creditsCannotBeReversed() {
        long guest = guestFixture.guestProfile("wallet-reverse-credit");
        long chargeId = walletLedgerService.credit(guest, LedgerKind.CHARGE, 5, 1003L);

        assertThatThrownBy(() -> walletLedgerService.reverse(guest, chargeId))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(WalletErrorCode.NOT_REVERSIBLE));
    }

    @Test
    void otherGuestsEntryCannotBeReversed() {
        long owner = guestFixture.guestProfile("wallet-owner");
        long other = guestFixture.guestProfile("wallet-other");
        walletLedgerService.credit(owner, LedgerKind.CHARGE, 5, 1004L);
        SpendResult spent = walletLedgerService.spend(owner, LedgerKind.UNLOCK_SLOT, 1, 79L);

        assertThatThrownBy(() -> walletLedgerService.reverse(other, spent.ledgerEntryId()))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(WalletErrorCode.NOT_REVERSIBLE));
    }

    @Test
    void hundredConcurrentSpendsNeverDoubleDeduct() throws Exception {
        long guest = guestFixture.guestProfile("wallet-race");
        walletLedgerService.credit(guest, LedgerKind.CHARGE, 40, 1005L);
        walletLedgerService.credit(guest, LedgerKind.BONUS, 10, 1005L);

        int requests = 100;
        ExecutorService executor = Executors.newFixedThreadPool(32);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger insufficient = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < requests; i++) {
                long unlockId = 5000L + i;
                futures.add(executor.submit(() -> {
                    start.await();
                    try {
                        walletLedgerService.spend(guest, LedgerKind.UNLOCK_SLOT, 1, unlockId);
                        success.incrementAndGet();
                    } catch (ApiException e) {
                        if (e.errorCode() == WalletErrorCode.INSUFFICIENT_STAMPS) {
                            insufficient.incrementAndGet();
                        } else {
                            throw e;
                        }
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get();
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(success.get()).isEqualTo(50);
        assertThat(insufficient.get()).isEqualTo(50);
        assertThat(walletLedgerService.balance(guest)).isEqualTo(new WalletBalance(0, 0));

        long walletId = walletRepository.findByGuestProfileId(guest).orElseThrow().getId();
        Object[] sums = ledgerRepository.sumDeltas(walletId).getFirst();
        assertThat(((Number) sums[0]).longValue()).isZero();
        assertThat(((Number) sums[1]).longValue()).isZero();
        assertThat(ledgerRepository.findByWalletIdOrderByIdAsc(walletId))
                .filteredOn(entry -> entry.getKind() == LedgerKind.UNLOCK_SLOT)
                .hasSize(50);
    }
}
