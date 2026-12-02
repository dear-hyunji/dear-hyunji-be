package com.dearhyunji.region.dto;

import java.util.List;

public record RegionGroupResponse(
        String id,
        String code,
        String name,
        List<RegionOptionResponse> travelZones
) {
    public RegionGroupResponse {
        travelZones = List.copyOf(travelZones);
    }
}
