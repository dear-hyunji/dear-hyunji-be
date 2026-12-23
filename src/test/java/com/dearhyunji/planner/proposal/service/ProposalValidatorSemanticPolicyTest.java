package com.dearhyunji.planner.proposal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import com.dearhyunji.planner.library.service.port.OwnedPlaceReader;
import com.dearhyunji.planner.proposal.domain.DraftContent;
import com.dearhyunji.planner.proposal.domain.SlotSource;
import com.dearhyunji.planner.proposal.dto.ValidationResultResponse;
import com.dearhyunji.planner.proposal.service.assist.SemanticCheck;

class ProposalValidatorSemanticPolicyTest {

    @ParameterizedTest
    @MethodSource("unavailableChecks")
    void AI_미검증_단계의_CHECK만으로는_제출을_차단하지_않는다(SemanticCheck semantic) {
        LocalDateTime now = LocalDateTime.of(2026, 12, 23, 15, 0);
        DraftContent.Item item = new DraftContent.Item("a", SlotSource.KAKAO_DIRECT, null, null, Set.of(),
                true, now, "12:00", "점심", "", false, false, 0, "", "");
        DraftContent content = new DraftContent(0,
                List.of(new DraftContent.Day(1, now.toLocalDate().plusDays(1), List.of(item))));

        ValidationResultResponse result = new ProposalValidator(mock(OwnedPlaceReader.class))
                .validate(1, content, semantic, Set.of(), now);

        assertThat(result.canSubmit()).isTrue();
        assertThat(result.problems()).isEmpty();
        assertThat(result.items().getFirst().kind()).isEqualTo("CHECK");
        assertThat(result.items().getFirst().needsResponse()).isFalse();
        assertThat(result.steps().get(2).kind()).isEqualTo("CHECK");
        assertThat(result.steps().get(2).unavailableReason()).isEqualTo(semantic.unavailableReason().name());
        assertThat(result.steps().get(2).retryAt()).isEqualTo(semantic.retryAt());
        assertThat(result.steps().get(2).result()).contains("미검증 상태");
    }

    static Stream<SemanticCheck> unavailableChecks() {
        return Stream.of(SemanticCheck.unavailable(), SemanticCheck.notChecked(),
                SemanticCheck.rateLimited(Instant.parse("2026-12-23T07:00:00Z")));
    }
}
