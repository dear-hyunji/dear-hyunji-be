package com.dearhyunji.common.llm;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;

/**
 * 외부 LLM 호출 비용을 줄이는 서버 메모리 캐시와 호출 수 제한(서버 한 대 기준).
 * 같은 주체가 같은 입력으로 TTL 안에 다시 부르면 지난 결과를 쓰고, 창 안에서 정한 횟수를 넘으면 부르지 않는다.
 * 기능마다 한도가 달라 각 기능이 자기 인스턴스를 만든다.
 *
 * @param <T> 캐시할 결과(불변 값)
 */
public class LlmCallGuard<T> {

    private final Clock clock;
    private final Duration cacheTtl;
    private final int maxCacheEntries;
    private final Duration limitWindow;
    private final int callsPerWindow;
    private final Map<String, Cached<T>> cache = new LinkedHashMap<>();
    private final Map<Long, Deque<Instant>> calls = new HashMap<>();

    public LlmCallGuard(Clock clock, Duration cacheTtl, int maxCacheEntries, Duration limitWindow,
            int callsPerWindow) {
        this.clock = clock;
        this.cacheTtl = cacheTtl;
        this.maxCacheEntries = maxCacheEntries;
        this.limitWindow = limitWindow;
        this.callsPerWindow = callsPerWindow;
    }

    public synchronized Optional<T> cached(long ownerId, String input) {
        Cached<T> hit = cache.get(key(ownerId, input));
        if (hit == null || !hit.expiresAt().isAfter(clock.instant())) {
            return Optional.empty();
        }
        return Optional.of(hit.value());
    }

    public synchronized void remember(long ownerId, String input, T value) {
        Instant now = clock.instant();
        String key = key(ownerId, input);
        cache.remove(key);
        if (cache.size() >= maxCacheEntries) {
            cache.values().removeIf(cached -> !cached.expiresAt().isAfter(now));
            if (cache.size() >= maxCacheEntries) {
                cache.remove(cache.keySet().iterator().next());
            }
        }
        cache.put(key, new Cached<>(value, now.plus(cacheTtl)));
    }

    /** 한도 안이면 이번 호출을 세고 true. */
    public synchronized boolean tryAcquire(long ownerId) {
        return acquire(ownerId).acquired();
    }

    /** 허용 여부와 거절 시 재시도 시각을 같은 시점에 계산한다. */
    public synchronized Acquisition acquire(long ownerId) {
        Instant now = clock.instant();
        Deque<Instant> recent = calls.computeIfAbsent(ownerId, id -> new ArrayDeque<>());
        while (!recent.isEmpty() && !recent.peekFirst().isAfter(now.minus(limitWindow))) {
            recent.pollFirst();
        }
        if (recent.size() >= callsPerWindow) {
            return new Acquisition(false, recent.peekFirst().plus(limitWindow));
        }
        recent.addLast(now);
        return new Acquisition(true, null);
    }

    /** 한도로 거절된 호출의 가장 이른 재시도 시점. 캐시 조회에는 한도가 적용되지 않는다. */
    public synchronized Optional<Instant> retryAt(long ownerId) {
        Instant now = clock.instant();
        Deque<Instant> recent = calls.get(ownerId);
        if (recent == null) {
            return Optional.empty();
        }
        while (!recent.isEmpty() && !recent.peekFirst().isAfter(now.minus(limitWindow))) {
            recent.pollFirst();
        }
        return recent.size() >= callsPerWindow
                ? Optional.of(recent.peekFirst().plus(limitWindow)) : Optional.empty();
    }

    private static String key(long ownerId, String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8));
            return ownerId + ":" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private record Cached<T>(T value, Instant expiresAt) {
    }

    public record Acquisition(boolean acquired, Instant retryAt) {
    }
}
