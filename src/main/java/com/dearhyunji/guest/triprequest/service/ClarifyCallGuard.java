package com.dearhyunji.guest.triprequest.service;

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

import com.dearhyunji.guest.triprequest.dto.ClarifyQuestionResponse;

@Component
class ClarifyCallGuard {

    static final Duration CACHE_TTL = Duration.ofMinutes(10);
    static final int MAX_CACHE_ENTRIES = 1_000;
    static final Duration LIMIT_WINDOW = Duration.ofHours(1);
    static final int CALLS_PER_WINDOW = 10;

    private final Clock clock;
    private final Map<String, Cached> cache = new HashMap<>();
    private final Map<Long, Deque<Instant>> calls = new HashMap<>();

    ClarifyCallGuard(Clock clock) {
        this.clock = clock;
    }

    synchronized Optional<List<ClarifyQuestionResponse>> cached(long accountId, String llmInput) {
        Cached hit = cache.get(key(accountId, llmInput));
        if (hit == null || !hit.expiresAt().isAfter(clock.instant())) {
            return Optional.empty();
        }
        return Optional.of(hit.questions());
    }

    synchronized void remember(long accountId, String llmInput, List<ClarifyQuestionResponse> questions) {
        Instant now = clock.instant();
        if (cache.size() >= MAX_CACHE_ENTRIES) {
            cache.values().removeIf(cached -> !cached.expiresAt().isAfter(now));
            if (cache.size() >= MAX_CACHE_ENTRIES) {
                cache.clear();
            }
        }
        cache.put(key(accountId, llmInput), new Cached(List.copyOf(questions), now.plus(CACHE_TTL)));
    }

    synchronized boolean tryAcquire(long accountId) {
        Instant now = clock.instant();
        Deque<Instant> recent = calls.computeIfAbsent(accountId, id -> new ArrayDeque<>());
        while (!recent.isEmpty() && !recent.peekFirst().isAfter(now.minus(LIMIT_WINDOW))) {
            recent.pollFirst();
        }
        if (recent.size() >= CALLS_PER_WINDOW) {
            return false;
        }
        recent.addLast(now);
        return true;
    }

    private static String key(long accountId, String llmInput) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(llmInput.getBytes(StandardCharsets.UTF_8));
            return accountId + ":" + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private record Cached(List<ClarifyQuestionResponse> questions, Instant expiresAt) {
    }
}
