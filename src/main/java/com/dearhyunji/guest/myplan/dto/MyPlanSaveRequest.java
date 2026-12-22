package com.dearhyunji.guest.myplan.dto;

import java.util.List;
import java.util.Map;

public record MyPlanSaveRequest(Map<Integer, List<String>> selected, Map<String, String> times) {

    public MyPlanSaveRequest(Map<Integer, List<String>> selected) {
        this(selected, null);
    }
}
