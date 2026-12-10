package com.dearhyunji.planner.proposal.service.assist;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.dearhyunji.planner.proposal.dto.AiPickResponse;

/**
 * AI 추천의 LLM 비용·지연을 줄인다. 작성 화면을 열 때마다 추천을 부르므로
 * - 같은 플래너가 같은 데이터(의뢰서·후보·메모가 모두 같음)로 다시 부르면 TTL 동안 지난 LLM 결과를 그대로 쓴다.
 *   의뢰서나 장소함이 바뀌면 데이터가 달라져 새로 부른다.
 * - 플래너마다 한 시간에 LLM을 부를 수 있는 횟수를 제한한다. 넘으면 호출하지 않고 규칙 추천으로 대신한다.
 * 서버 메모리에만 두므로 서버마다 따로 센다(지금은 서버 한 대).
 */
@Component
class AiPickCallGuard {

    static final Duration CACHE_TTL = Duration.ofMinutes(10);
    static final int MAX_CACHE_ENTRIES = 1_000;
    static final Duration LIMIT_WINDOW = Duration.ofHours(1);
    static final int CALLS_PER_WINDOW = 20;

    private final Clock clock;
    private final Map<String, Cached> cache = new HashMap<>();
    private final Map<Long, Deque<Instant>> calls = new HashMap<>();

    AiPickCallGuard(Clock clock) {
        this.clock = clock;
    }

    synchronized Optional<List<AiPickResponse>> cached(long plannerId, String userData) {
        Cached hit = cache.get(key(plannerId, userData));
        if (hit == null || !hit.expiresAt().isAfter(clock.instant())) {
            return Optional.empty();
        }
        return Optional.of(hit.picks());
    }

    synchronized void remember(long plannerId, String userData, List<AiPickResponse> picks) {
        Instant now = clock.instant();
        if (cache.size() >= MAX_CACHE_ENTRIES) {
            cache.values().removeIf(cached -> !cached.expiresAt().isAfter(now));
            if (cache.size() >= MAX_CACHE_ENTRIES) {
                cache.clear();
            }
        }
        cache.put(key(plannerId, userData), new Cached(List.copyOf(picks), now.plus(CACHE_TTL)));
    }

    /** 이번 시간 창에 호출 여유가 있으면 한 번을 쓰고 true. */
    synchronized boolean tryAcquire(long plannerId) {
        Instant now = clock.instant();
        Deque<Instant> recent = calls.computeIfAbsent(plannerId, id -> new ArrayDeque<>());
        while (!recent.isEmpty() && !recent.peekFirst().isAfter(now.minus(LIMIT_WINDOW))) {
            recent.pollFirst();
        }
        if (recent.size() >= CALLS_PER_WINDOW) {
            return false;
        }
        recent.addLast(now);
        return true;
    }

    private static String key(long plannerId, String userData) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(userData.getBytes(StandardCharsets.UTF_8));
            return plannerId + ":" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private record Cached(List<AiPickResponse> picks, Instant expiresAt) {
    }
}
