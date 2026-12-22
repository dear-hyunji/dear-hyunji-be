package com.dearhyunji.planner.proposal.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.OptionalInt;

import org.junit.jupiter.api.Test;

class ReceivedProposalLockedLegTest {

    @Test
    void 잠긴_칸이_끼는_이동은_5분_단위로_반올림한_시간만_보이고_시간을_모르면_열면_보여요() {
        assertThat(ReceivedProposalDetailService.lockedLeg(OptionalInt.of(37))).isEqualTo("이동 약 35분");
        assertThat(ReceivedProposalDetailService.lockedLeg(OptionalInt.of(38))).isEqualTo("이동 약 40분");
        assertThat(ReceivedProposalDetailService.lockedLeg(OptionalInt.of(1))).isEqualTo("이동 약 5분");
        assertThat(ReceivedProposalDetailService.lockedLeg(OptionalInt.of(63))).isEqualTo("이동 약 1시간 5분");
        assertThat(ReceivedProposalDetailService.lockedLeg(OptionalInt.empty()))
                .isEqualTo(ReceivedProposalDetailService.LOCKED_LEG);
    }
}
