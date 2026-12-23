package com.dearhyunji.planner.proposal.service.assist;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;

class SemanticCheckTest {
    @Test
    void 미검증_사유를_빠뜨린_결과는_만들_수_없다() {
        assertThatThrownBy(() -> new SemanticCheck(SemanticCheck.Status.UNAVAILABLE, Map.of(), null, null))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("reason");
    }
}
