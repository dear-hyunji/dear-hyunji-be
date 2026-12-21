package com.dearhyunji.planner.proposal.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.dearhyunji.planner.proposal.service.ReceivedProposalDetailService.Axis;

/** 지도 범위는 열린 칸으로만 잡아 잠긴 칸 좌표를 역산할 수 없게 한다. */
class ReceivedProposalMapFrameTest {

    @Test
    void 열린_칸으로_잡은_범위에서_열린_칸은_정확히_잠긴_칸은_범위에_붙여_10_단위로_준다() {
        Axis axis = new Axis(128.0, 128.8, true);

        assertThat(axis.position(128.3, true, false)).isEqualTo(40);
        assertThat(axis.position(128.33, false, false)).isEqualTo(40);
        // 범위 밖 잠긴 칸은 끝(10·90)에 붙어서 실제 좌표가 드러나지 않는다.
        assertThat(axis.position(127.1, false, false)).isEqualTo(10);
        assertThat(axis.position(130.0, false, false)).isEqualTo(90);
        // 위도는 북쪽이 위다.
        assertThat(axis.position(128.8, true, true)).isEqualTo(10);
    }

    @Test
    void 열린_칸이_퍼져_있지_않아_전체_칸으로_잡은_범위면_열린_칸도_반올림한다() {
        Axis axis = new Axis(128.0, 128.8, false);

        assertThat(axis.position(128.3, true, false)).isEqualTo(40);
        assertThat(axis.position(128.33, true, false)).isEqualTo(40);
        assertThat(new Axis(128.0, 128.0, true).position(128.0, true, false)).isEqualTo(50);
    }
}
