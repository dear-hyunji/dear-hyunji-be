package com.dearhyunji.planner.profile.service.port;

import java.time.LocalDateTime;

public record PlannerProfileSnapshot(
        long plannerId,
        long accountId,
        long regionId,
        LocalDateTime onboardedAt,
        LocalDateTime regionChangedAt
) {
}
