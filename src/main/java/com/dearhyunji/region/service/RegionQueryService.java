package com.dearhyunji.region.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.region.domain.Region;
import com.dearhyunji.region.domain.RegionType;
import com.dearhyunji.region.dto.RegionGroupResponse;
import com.dearhyunji.region.dto.RegionOptionResponse;
import com.dearhyunji.region.repository.ActiveRegionRow;
import com.dearhyunji.region.repository.RegionRepository;
import com.dearhyunji.region.service.port.RegionReader;
import com.dearhyunji.region.service.port.RegionSnapshot;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RegionQueryService implements RegionReader {

    private final RegionRepository regionRepository;

    public RegionQueryService(RegionRepository regionRepository) {
        this.regionRepository = regionRepository;
    }

    public List<RegionGroupResponse> getActiveRegionTree() {
        List<ActiveRegionRow> rows = regionRepository.findActiveHierarchy(
                RegionType.SIDO,
                RegionType.SIGUNGU
        );
        Map<Long, RegionGroupAccumulator> groups = new LinkedHashMap<>();

        for (ActiveRegionRow row : rows) {
            RegionGroupAccumulator group = groups.computeIfAbsent(
                    row.getSidoId(),
                    ignored -> new RegionGroupAccumulator(
                            row.getSidoId(),
                            row.getSidoCode(),
                            row.getSidoName()
                    )
            );
            group.sigungu().add(new RegionOptionResponse(
                    String.valueOf(row.getSigunguId()),
                    row.getSigunguCode(),
                    row.getSigunguName()
            ));
        }

        return groups.values().stream()
                .map(RegionGroupAccumulator::toResponse)
                .toList();
    }

    @Override
    public RegionSnapshot getRegion(long regionId) {
        return snapshot(findRegion(regionId));
    }

    @Override
    public RegionSnapshot getSelectableRegion(long regionId) {
        Region region = findRegion(regionId);
        Region parent = region.getParent();
        if (!region.isActive()
                || region.getType() != RegionType.SIGUNGU
                || parent == null
                || !parent.isActive()
                || parent.getType() != RegionType.SIDO) {
            throw new ApiException(RegionErrorCode.REGION_INVALID);
        }
        return snapshot(region);
    }

    private Region findRegion(long regionId) {
        return regionRepository.findWithParentById(regionId)
                .orElseThrow(() -> new ApiException(RegionErrorCode.REGION_NOT_FOUND));
    }

    private RegionSnapshot snapshot(Region region) {
        Region parent = region.getParent();
        return new RegionSnapshot(
                region.getId(),
                region.getCode(),
                region.getName(),
                region.getType(),
                parent == null ? null : parent.getId(),
                parent == null ? null : parent.getCode(),
                parent == null ? null : parent.getName(),
                region.isActive()
        );
    }

    private record RegionGroupAccumulator(
            Long id,
            String code,
            String name,
            List<RegionOptionResponse> sigungu
    ) {
        private RegionGroupAccumulator(Long id, String code, String name) {
            this(id, code, name, new ArrayList<>());
        }

        private RegionGroupResponse toResponse() {
            return new RegionGroupResponse(String.valueOf(id), code, name, sigungu);
        }
    }
}
