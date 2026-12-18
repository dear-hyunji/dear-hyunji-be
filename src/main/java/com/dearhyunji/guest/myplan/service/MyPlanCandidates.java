package com.dearhyunji.guest.myplan.service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.guest.myplan.domain.MyPlanErrorCode;
import com.dearhyunji.guest.myplan.service.port.MyPlanSlot;

final class MyPlanCandidates {

    record Candidate(MyPlanSlot slot, int day, String plannerLabel, boolean selectable) {
    }

    private final Map<Long, Candidate> bySlotId = new LinkedHashMap<>();

    MyPlanCandidates(List<Candidate> candidates) {
        candidates.forEach(candidate -> bySlotId.put(candidate.slot().slotId(), candidate));
    }

    List<Candidate> all() {
        return List.copyOf(bySlotId.values());
    }

    boolean isSelectable(long slotId) {
        Candidate candidate = bySlotId.get(slotId);
        return candidate != null && candidate.selectable();
    }

    List<Candidate> requireSelectable(Collection<Long> slotIds) {
        return slotIds.stream()
                .map(id -> {
                    Candidate candidate = bySlotId.get(id);
                    if (candidate == null || !candidate.selectable()) {
                        throw new ApiException(MyPlanErrorCode.NOT_UNLOCKED);
                    }
                    return candidate;
                })
                .toList();
    }
}
