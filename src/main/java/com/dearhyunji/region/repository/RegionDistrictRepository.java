package com.dearhyunji.region.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dearhyunji.region.domain.RegionDistrict;

public interface RegionDistrictRepository extends JpaRepository<RegionDistrict, Long> {

    List<RegionDistrict> findAllByOrderByRegionIdAscDisplayOrderAsc();

    List<RegionDistrict> findByRegionId(Long regionId);
}
