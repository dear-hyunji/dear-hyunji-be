package com.dearhyunji.devdata;

public record SeedResult(
        boolean skipped,
        int planners,
        int guests,
        int payments,
        int tripRequests,
        int proposals,
        int unlocks,
        int reviews
) {

    static SeedResult alreadySeeded() {
        return new SeedResult(true, 0, 0, 0, 0, 0, 0, 0);
    }
}
