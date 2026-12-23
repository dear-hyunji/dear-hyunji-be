package com.dearhyunji.common.llm;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class LlmCallGuardTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2027-01-04T00:00:00Z"));
    private final LlmCallGuard<String> guard = new LlmCallGuard<>(clock, Duration.ofMinutes(10), 2,
            Duration.ofHours(1), 3);

    @Test
    void 같은_주체가_같은_입력이면_TTL_동안_지난_결과를_쓴다() {
        guard.remember(1L, "input", "result");

        assertThat(guard.cached(1L, "input")).contains("result");
        assertThat(guard.cached(1L, "other")).isEmpty();
        assertThat(guard.cached(2L, "input")).isEmpty();

        clock.advance(Duration.ofMinutes(10));
        assertThat(guard.cached(1L, "input")).isEmpty();
    }

    @Test
    void 캐시가_가득_차면_비우고_새로_담는다() {
        guard.remember(1L, "a", "A");
        guard.remember(1L, "b", "B");
        guard.remember(1L, "c", "C");

        assertThat(guard.cached(1L, "c")).contains("C");
        assertThat(guard.cached(1L, "a")).isEmpty();
    }

    @Test
    void 주체마다_창_안에서_정한_횟수까지만_부른다() {
        for (int i = 0; i < 3; i++) {
            assertThat(guard.tryAcquire(1L)).isTrue();
        }
        assertThat(guard.tryAcquire(1L)).isFalse();
        assertThat(guard.retryAt(1L)).contains(clock.instant().plus(Duration.ofHours(1)));
        assertThat(guard.tryAcquire(2L)).isTrue();
        assertThat(guard.retryAt(2L)).isEmpty();

        clock.advance(Duration.ofHours(1));
        assertThat(guard.retryAt(1L)).isEmpty();
        assertThat(guard.tryAcquire(1L)).isTrue();
    }

    private static final class MutableClock extends Clock {

        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
