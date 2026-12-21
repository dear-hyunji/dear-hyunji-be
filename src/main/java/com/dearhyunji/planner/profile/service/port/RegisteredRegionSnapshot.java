package com.dearhyunji.planner.profile.service.port;

public record RegisteredRegionSnapshot(
        long plannerId,
        long regionId,
        String regionCode,
        String regionName,
        long groupId,
        String groupCode,
        String groupName
) {
}
