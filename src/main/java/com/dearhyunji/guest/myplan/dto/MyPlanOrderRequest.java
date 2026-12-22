package com.dearhyunji.guest.myplan.dto;

import java.util.List;
import java.util.Map;

/** visits가 있으면 그것만 쓴다(같은 칸이 여러 번 올 수 있음). 없으면 slotIds + 칸별 times. */
public record MyPlanOrderRequest(Integer day, List<String> slotIds, Map<String, String> times,
        List<MyPlanVisit> visits) {

    public MyPlanOrderRequest(Integer day, List<String> slotIds) {
        this(day, slotIds, null, null);
    }

    public MyPlanOrderRequest(Integer day, List<String> slotIds, Map<String, String> times) {
        this(day, slotIds, times, null);
    }

    public static MyPlanOrderRequest ofVisits(Integer day, List<MyPlanVisit> visits) {
        return new MyPlanOrderRequest(day, null, null, visits);
    }
}
