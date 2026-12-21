package com.dearhyunji.region.service.port;

import com.dearhyunji.region.domain.RegionType;

public record RegionSnapshot(
        long id,
        String code,
        String name,
        RegionType type,
        Long parentId,
        String parentCode,
        String parentName,
        boolean active
) {
}
