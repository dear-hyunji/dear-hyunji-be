package com.dearhyunji.guest.mypage.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class UnlockedLabelTest {

    @Test
    void 칸을_하나씩_열어_가린_칸을_모두_열었으면_모두_열람으로_보인다() {
        assertThat(UnlockedProposalQueryService.unlockedLabel(true, 1, 3)).isEqualTo("전체 열기");
        assertThat(UnlockedProposalQueryService.unlockedLabel(false, 1, 1)).isEqualTo("칸 1개 열어 모두 열람");
        assertThat(UnlockedProposalQueryService.unlockedLabel(false, 1, 2)).isEqualTo("칸 1개 열기");
        assertThat(UnlockedProposalQueryService.unlockedLabel(false, 2, 0)).isEqualTo("칸 2개 열기");
    }
}
