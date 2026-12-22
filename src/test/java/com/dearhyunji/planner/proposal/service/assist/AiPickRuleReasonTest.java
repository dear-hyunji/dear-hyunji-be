package com.dearhyunji.planner.proposal.service.assist;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AiPickRuleReasonTest {

    @Test
    void 규칙_추천_문구에는_카카오_세부_분류를_붙여_장소마다_다르게_하고_카테고리와_같으면_붙이지_않는다() {
        assertThat(AiPickService.detail("음식점 > 한식 > 냉면", "식당")).isEqualTo("(냉면)");
        assertThat(AiPickService.detail("음식점 > 카페", "카페")).isEmpty();
        assertThat(AiPickService.detail("분류", "카페")).isEmpty();
        assertThat(AiPickService.detail(null, "카페")).isEmpty();
    }
}
