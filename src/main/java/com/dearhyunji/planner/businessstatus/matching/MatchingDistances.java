package com.dearhyunji.planner.businessstatus.matching;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 매칭 거리 기준(m). 시연 권역 실제 장소 표본으로 조정할 수 있게 설정값으로 둔다 (ADR-0006 4절).
 *
 * @param strongMeters    상호가 같을 때 강한 일치로 보는 거리
 * @param weakMeters      상호가 한쪽에 포함될 때 약한 일치로 보는 거리
 * @param candidateMeters 후보로 찾는 반경
 */
@ConfigurationProperties(prefix = "app.public-business.matching")
public record MatchingDistances(double strongMeters, double weakMeters, double candidateMeters) {

    public MatchingDistances {
        if (strongMeters <= 0 || weakMeters < strongMeters || candidateMeters < weakMeters) {
            throw new IllegalArgumentException(
                    "app.public-business.matching distances must satisfy 0 < strong <= weak <= candidate");
        }
    }
}
