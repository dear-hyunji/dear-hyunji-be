package com.dearhyunji.guest.review.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.guest.review.repository.ReviewRepository;
import com.dearhyunji.guest.review.service.port.LocalScore;
import com.dearhyunji.guest.review.service.port.LocalScoreReader;

@Component
public class LocalScoreAdapter implements LocalScoreReader {

    public static final int PRIOR_SCORE = 50;
    public static final int PRIOR_WEIGHT = 5;

    private final ReviewRepository reviewRepository;

    public LocalScoreAdapter(ReviewRepository reviewRepository) {
        this.reviewRepository = reviewRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, LocalScore> getLocalScores(List<Long> plannerIds) {
        Set<Long> ids = plannerIds.stream().filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, LocalScore> scores = new HashMap<>();
        ids.forEach(id -> scores.put(id, new LocalScore(PRIOR_SCORE, 0)));
        reviewRepository.sumCountedScores(ids).forEach(row -> {
            long count = (Long) row[1];
            long sum = ((Number) row[2]).longValue();
            scores.put((Long) row[0], new LocalScore(bayesian(sum, count), count));
        });
        return scores;
    }

    static int bayesian(long sum, long count) {
        return (int) Math.round((double) (PRIOR_SCORE * PRIOR_WEIGHT + sum) / (PRIOR_WEIGHT + count));
    }
}
