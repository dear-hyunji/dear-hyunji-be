package com.dearhyunji.devdata;

/**
 * @param prefix 같은 DB에 여러 벌을 만들 때 계정 이름 앞에 붙인다. 기본은 빈 값
 */
public record SeedOptions(
        String prefix,
        int planners,
        int guests,
        int requestsPerGuest,
        int zones,
        long randomSeed
) {
}
