package com.dearhyunji.planner.businessstatus.repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.planner.businessstatus.domain.PublicBusinessLicense;

public interface PublicBusinessLicenseRepository extends JpaRepository<PublicBusinessLicense, Long> {

    /** 같은 정규화 도로명 주소이거나 좌표가 사각형 안인 행. 정확한 거리는 매칭에서 다시 잰다. */
    @Query("""
            select l from PublicBusinessLicense l
            where l.source in :sources
              and ((:road is not null and l.normalizedRoadAddress = :road)
                or (l.latitude between :minLat and :maxLat and l.longitude between :minLng and :maxLng))
            """)
    List<PublicBusinessLicense> findCandidates(@Param("sources") Collection<String> sources,
            @Param("road") String normalizedRoadAddress,
            @Param("minLat") BigDecimal minLatitude, @Param("maxLat") BigDecimal maxLatitude,
            @Param("minLng") BigDecimal minLongitude, @Param("maxLng") BigDecimal maxLongitude);

    Optional<PublicBusinessLicense> findBySourceAndManagementNo(String source, String managementNo);
}
