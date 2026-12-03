package com.dearhyunji.planner.profile.service.port;

import java.util.Optional;

public interface PlannerProfileReader {

    Optional<PlannerProfileSnapshot> findByAccountId(long accountId);

    PlannerProfileSnapshot getByPlannerId(long plannerId);

    boolean isOnboarded(long accountId);
}
