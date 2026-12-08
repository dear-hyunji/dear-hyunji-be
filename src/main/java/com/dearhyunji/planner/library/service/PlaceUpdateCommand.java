package com.dearhyunji.planner.library.service;

import java.util.Set;

import com.dearhyunji.planner.library.domain.ClosedDay;

public record PlaceUpdateCommand(
        String memo,
        Set<ClosedDay> closedDays,
        boolean operatingInfoConfirmed
) {
    public PlaceUpdateCommand {
        closedDays = closedDays == null ? Set.of() : Set.copyOf(closedDays);
    }
}
