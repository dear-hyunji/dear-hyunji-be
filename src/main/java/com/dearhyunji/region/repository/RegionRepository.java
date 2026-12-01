package com.dearhyunji.region.repository;

import java.util.List;
import java.util.Optional;

import com.dearhyunji.region.domain.Region;
import com.dearhyunji.region.domain.RegionType;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RegionRepository extends JpaRepository<Region, Long> {

    @EntityGraph(attributePaths = "parent")
    @Query("select region from Region region where region.id = :id")
    Optional<Region> findWithParentById(@Param("id") long id);

    @Query("""
            select parent.id as groupId,
                   parent.code as groupCode,
                   parent.name as groupName,
                   child.id as travelZoneId,
                   child.code as travelZoneCode,
                   child.name as travelZoneName
              from Region child
              join child.parent parent
             where parent.type = :groupType
               and child.type = :travelZoneType
               and parent.active = true
               and child.active = true
             order by parent.displayOrder, parent.code,
                      child.displayOrder, child.code
            """)
    List<ActiveRegionRow> findActiveHierarchy(
            @Param("groupType") RegionType groupType,
            @Param("travelZoneType") RegionType travelZoneType
    );
}
