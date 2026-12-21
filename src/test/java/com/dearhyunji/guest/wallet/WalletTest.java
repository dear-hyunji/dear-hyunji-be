package com.dearhyunji.guest.wallet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.domain.Wallet;
import com.dearhyunji.guest.wallet.domain.WalletErrorCode;
import com.dearhyunji.guest.wallet.domain.WalletLedgerEntry;

class WalletTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 2, 12, 0);

    @Test
    void chargeGoesToPaidAndBonusToBonus() {
        Wallet wallet = Wallet.open(1L, NOW);

        wallet.credit(LedgerKind.CHARGE, 30, 10L, NOW);
        WalletLedgerEntry bonus = wallet.credit(LedgerKind.BONUS, 5, 10L, NOW);

        assertThat(wallet.getPaidBalance()).isEqualTo(30);
        assertThat(wallet.getBonusBalance()).isEqualTo(5);
        assertThat(bonus.getPaidBalanceAfter()).isEqualTo(30);
        assertThat(bonus.getBonusBalanceAfter()).isEqualTo(5);
    }

    @Test
    void spendUsesBonusFirstThenPaid() {
        Wallet wallet = Wallet.open(1L, NOW);
        wallet.credit(LedgerKind.CHARGE, 30, 10L, NOW);
        wallet.credit(LedgerKind.BONUS, 5, 10L, NOW);

        WalletLedgerEntry spent = wallet.spend(LedgerKind.UNLOCK_ALL, 8, 99L, NOW);

        assertThat(spent.getBonusSpent()).isEqualTo(5);
        assertThat(spent.getPaidSpent()).isEqualTo(3);
        assertThat(wallet.getBonusBalance()).isZero();
        assertThat(wallet.getPaidBalance()).isEqualTo(27);
    }

    @Test
    void spendMoreThanBalanceFailsWithoutChangingBalance() {
        Wallet wallet = Wallet.open(1L, NOW);
        wallet.credit(LedgerKind.CHARGE, 3, 10L, NOW);

        assertThatThrownBy(() -> wallet.spend(LedgerKind.UNLOCK_SLOT, 4, 99L, NOW))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(WalletErrorCode.INSUFFICIENT_STAMPS));
        assertThat(wallet.getTotalBalance()).isEqualTo(3);
    }

    @Test
    void wrongKindOrNonPositiveAmountIsRejected() {
        Wallet wallet = Wallet.open(1L, NOW);

        assertThatThrownBy(() -> wallet.credit(LedgerKind.UNLOCK_ALL, 1, null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> wallet.spend(LedgerKind.CHARGE, 1, null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> wallet.credit(LedgerKind.CHARGE, 0, null, NOW))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
