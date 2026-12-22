package com.dearhyunji.planner.library.service;

import java.util.Map;
import java.util.Set;

import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.OpeningHours;

public record PlaceUpdateCommand(
        String memo,
        Set<ClosedDay> closedDays,
        /** null이면 영업 시간을 바꾸지 않는다. */
        Map<ClosedDay, OpeningHours> openingHours,
        boolean operatingInfoConfirmed
) {
    public PlaceUpdateCommand {
        closedDays = closedDays == null ? Set.of() : Set.copyOf(closedDays);
        openingHours = openingHours == null ? null : Map.copyOf(openingHours);
    }

    public PlaceUpdateCommand(String memo, Set<ClosedDay> closedDays, boolean operatingInfoConfirmed) {
        this(memo, closedDays, null, operatingInfoConfirmed);
    }
}
