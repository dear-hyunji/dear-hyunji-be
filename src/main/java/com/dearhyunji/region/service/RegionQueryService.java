package com.dearhyunji.region.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.region.domain.Region;
import com.dearhyunji.region.domain.RegionDistrict;
import com.dearhyunji.region.domain.RegionType;
import com.dearhyunji.region.dto.RegionGroupResponse;
import com.dearhyunji.region.dto.RegionOptionResponse;
import com.dearhyunji.region.repository.ActiveRegionRow;
import com.dearhyunji.region.repository.RegionDistrictRepository;
import com.dearhyunji.region.repository.RegionRepository;
import com.dearhyunji.region.service.port.RegionArea;
import com.dearhyunji.region.service.port.RegionAreaReader;
import com.dearhyunji.region.service.port.RegionReader;
import com.dearhyunji.region.service.port.RegionSnapshot;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class RegionQueryService implements RegionReader, RegionAreaReader {

    private final RegionRepository regionRepository;
    private final RegionDistrictRepository districtRepository;

    public RegionQueryService(RegionRepository regionRepository, RegionDistrictRepository districtRepository) {
        this.regionRepository = regionRepository;
        this.districtRepository = districtRepository;
    }

    public List<RegionGroupResponse> getActiveRegionTree() {
        List<ActiveRegionRow> rows = regionRepository.findActiveHierarchy(
                RegionType.REGION_GROUP,
                RegionType.TRAVEL_ZONE
        );
        Map<Long, List<String>> districts = districtRepository.findAllByOrderByRegionIdAscDisplayOrderAsc().stream()
                .collect(Collectors.groupingBy(RegionDistrict::getRegionId,
                        Collectors.mapping(RegionDistrict::displayName, Collectors.toList())));
        Map<Long, RegionGroupAccumulator> groups = new LinkedHashMap<>();

        for (ActiveRegionRow row : rows) {
            RegionGroupAccumulator group = groups.computeIfAbsent(
                    row.getGroupId(),
                    ignored -> new RegionGroupAccumulator(
                            row.getGroupId(),
                            row.getGroupCode(),
                            row.getGroupName()
                    )
            );
            group.travelZones().add(new RegionOptionResponse(
                    String.valueOf(row.getTravelZoneId()),
                    row.getTravelZoneCode(),
                    row.getTravelZoneName(),
                    districts.getOrDefault(row.getTravelZoneId(), List.of())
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
        Region region = regionRepository.findWithParentById(regionId)
                .orElseThrow(() -> new ApiException(RegionErrorCode.REGION_INVALID));
        Region parent = region.getParent();
        if (!region.isActive()
                || region.getType() != RegionType.TRAVEL_ZONE
                || parent == null
                || !parent.isActive()
                || parent.getType() != RegionType.REGION_GROUP) {
            throw new ApiException(RegionErrorCode.REGION_INVALID);
        }
        return snapshot(region);
    }

    @Override
    public RegionArea getArea(long regionId) {
        Set<String> wholeSidos = new HashSet<>();
        Set<String> sigungus = new HashSet<>();
        for (RegionDistrict district : districtRepository.findByRegionId(regionId)) {
            if (district.getSigungu() == null) {
                wholeSidos.add(district.getSido());
            } else {
                sigungus.add(district.getSido() + " " + district.getSigungu());
            }
        }
        return new RegionArea(wholeSidos, sigungus);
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
            List<RegionOptionResponse> travelZones
    ) {
        private RegionGroupAccumulator(Long id, String code, String name) {
            this(id, code, name, new ArrayList<>());
        }

        private RegionGroupResponse toResponse() {
            return new RegionGroupResponse(String.valueOf(id), code, name, travelZones);
        }
    }
}
