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
    void 캐시가_가득_차면_가장_오래된_것만_지우고_다른_주체의_결과는_보존한다() {
        guard.remember(1L, "a", "A");
        guard.remember(2L, "b", "B");
        guard.remember(1L, "c", "C");

        assertThat(guard.cached(1L, "c")).contains("C");
        assertThat(guard.cached(1L, "a")).isEmpty();
        assertThat(guard.cached(2L, "b")).contains("B");
    }

    @Test
    void 같은_키를_갱신하면_다른_주체의_결과를_지우지_않는다() {
        guard.remember(1L, "a", "A");
        guard.remember(2L, "b", "B");
        guard.remember(1L, "a", "updated");
        assertThat(guard.cached(2L, "b")).contains("B");
        assertThat(guard.cached(1L, "a")).contains("updated");
    }

    @Test
    void 거절할_때의_재시도_시각은_창이_지난_뒤에도_결과에_남는다() {
        for (int i = 0; i < 3; i++) {
            guard.acquire(1L);
        }
        LlmCallGuard.Acquisition denied = guard.acquire(1L);
        clock.advance(Duration.ofHours(1));
        assertThat(denied.acquired()).isFalse();
        assertThat(denied.retryAt()).isEqualTo(clock.instant());
        assertThat(guard.acquire(1L).acquired()).isTrue();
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
