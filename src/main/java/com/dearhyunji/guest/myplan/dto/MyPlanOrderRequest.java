package com.dearhyunji.guest.myplan.dto;

import java.util.List;
import java.util.Map;

public record MyPlanOrderRequest(Integer day, List<String> slotIds, Map<String, String> times) {

    public MyPlanOrderRequest(Integer day, List<String> slotIds) {
        this(day, slotIds, null);
    }
}
