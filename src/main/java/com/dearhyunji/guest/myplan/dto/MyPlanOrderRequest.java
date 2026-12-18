package com.dearhyunji.guest.myplan.dto;

import java.util.List;

public record MyPlanOrderRequest(Integer day, List<String> slotIds) {
}
