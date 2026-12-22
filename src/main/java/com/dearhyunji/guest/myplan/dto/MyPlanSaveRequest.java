package com.dearhyunji.guest.myplan.dto;

import java.util.List;
import java.util.Map;

/** visits가 있으면 그것만 쓴다. 없으면 예전 모양(selected + 칸별 times)으로 읽는다. */
public record MyPlanSaveRequest(Map<Integer, List<String>> selected, Map<String, String> times,
        Map<Integer, List<MyPlanVisit>> visits) {

    public MyPlanSaveRequest(Map<Integer, List<String>> selected) {
        this(selected, null, null);
    }

    public MyPlanSaveRequest(Map<Integer, List<String>> selected, Map<String, String> times) {
        this(selected, times, null);
    }

    public static MyPlanSaveRequest ofVisits(Map<Integer, List<MyPlanVisit>> visits) {
        return new MyPlanSaveRequest(null, null, visits);
    }
}
