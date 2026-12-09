package com.dearhyunji.planner.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.dearhyunji.planner.settlement.domain.SettlementFee;

class SettlementFeeTest {

    @Test
    void 수수료는_매출_곱하기_수수료율이고_1원_미만은_버린다() {
        assertThat(SettlementFee.feeWon(3000, 5000)).isEqualTo(1500);
        assertThat(SettlementFee.feeWon(3000, 0)).isZero();
        // 100원 × 33.33% = 33.33원 → 33원
        assertThat(SettlementFee.feeWon(100, 3333)).isEqualTo(33);
    }

    @Test
    void 되돌림_수수료는_원래_열람_수수료와_정확히_상쇄된다() {
        long unlock = SettlementFee.feeWon(100, 3333);
        long reversal = SettlementFee.feeWon(-100, 3333);

        assertThat(reversal).isEqualTo(-33);
        assertThat(unlock + reversal).isZero();
    }

    @Test
    void 수수료율이_범위를_벗어나면_거절한다() {
        assertThatThrownBy(() -> SettlementFee.feeWon(100, 10_001)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> SettlementFee.feeWon(100, -1)).isInstanceOf(IllegalArgumentException.class);
    }
}
