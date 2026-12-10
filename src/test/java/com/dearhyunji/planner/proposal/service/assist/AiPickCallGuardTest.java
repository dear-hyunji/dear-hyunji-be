package com.dearhyunji.planner.proposal.service.assist;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.dearhyunji.planner.proposal.dto.AiPickResponse;

class AiPickCallGuardTest {

    private final MutableClock clock = new MutableClock(Instant.parse("2027-01-04T00:00:00Z"));
    private final AiPickCallGuard guard = new AiPickCallGuard(clock);
    private final List<AiPickResponse> picks = List.of(new AiPickResponse("1", "바다 카페", "이유"));

    @Test
    void 같은_플래너가_같은_데이터로_부르면_TTL_동안_지난_결과를_쓴다() {
        guard.remember(1L, "data", picks);

        assertThat(guard.cached(1L, "data")).contains(picks);
        assertThat(guard.cached(1L, "changed data")).isEmpty();
        assertThat(guard.cached(2L, "data")).isEmpty();

        clock.advance(AiPickCallGuard.CACHE_TTL);
        assertThat(guard.cached(1L, "data")).isEmpty();
    }

    @Test
    void 플래너마다_한_시간에_정한_횟수까지만_부르고_시간이_지나면_다시_부른다() {
        for (int i = 0; i < AiPickCallGuard.CALLS_PER_WINDOW; i++) {
            assertThat(guard.tryAcquire(1L)).isTrue();
            clock.advance(Duration.ofSeconds(1));
        }
        assertThat(guard.tryAcquire(1L)).isFalse();
        assertThat(guard.tryAcquire(2L)).isTrue();

        // 0초부터 1초 간격으로 불렀다. 지금(20초)에서 한 시간 뒤 첫 호출만 창을 벗어나 한 번 더 부를 수 있다.
        clock.advance(AiPickCallGuard.LIMIT_WINDOW.minusSeconds(AiPickCallGuard.CALLS_PER_WINDOW));
        assertThat(guard.tryAcquire(1L)).isTrue();
        assertThat(guard.tryAcquire(1L)).isFalse();
    }

    @Test
    void 메모와_요청사항의_전화번호와_이메일을_가린다() {
        assertThat(AiPickService.maskContacts("사장님 010-1234-5678, 매장 033 123 4567, +82 10 9876 5432"))
                .isEqualTo("사장님 [연락처], 매장 [연락처], [연락처]");
        assertThat(AiPickService.maskContacts("예약은 owner.kim+trip@example.co.kr 로"))
                .isEqualTo("예약은 [연락처] 로");
        // 가격·영업시간·날짜 같은 숫자는 그대로 둔다.
        assertThat(AiPickService.maskContacts("2층 창가, 1인 15000원, 10:00-21:00, 2027-01-04"))
                .isEqualTo("2층 창가, 1인 15000원, 10:00-21:00, 2027-01-04");
        assertThat(AiPickService.maskContacts(null)).isEmpty();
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
