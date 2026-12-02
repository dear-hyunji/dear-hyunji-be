package com.dearhyunji.region.controller;

import java.util.List;

import com.dearhyunji.region.dto.RegionGroupResponse;
import com.dearhyunji.region.service.RegionQueryService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/regions")
@Tag(name = "Region", description = "서비스 여행권역 조회")
public class RegionController {

    private final RegionQueryService regionQueryService;

    public RegionController(RegionQueryService regionQueryService) {
        this.regionQueryService = regionQueryService;
    }

    @GetMapping
    @Operation(summary = "여행권역 목록 조회", description = "활성 상위 지역과 선택 가능한 하위 여행권역을 반환합니다.")
    @ApiResponse(responseCode = "200", description = "여행권역 목록 조회 성공")
    public List<RegionGroupResponse> regions() {
        return regionQueryService.getActiveRegionTree();
    }
}
