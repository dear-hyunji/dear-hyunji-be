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
            select parent.id as sidoId,
                   parent.code as sidoCode,
                   parent.name as sidoName,
                   child.id as sigunguId,
                   child.code as sigunguCode,
                   child.name as sigunguName
              from Region child
              join child.parent parent
             where parent.type = :sidoType
               and child.type = :sigunguType
               and parent.active = true
               and child.active = true
             order by parent.displayOrder, parent.code,
                      child.displayOrder, child.code
            """)
    List<ActiveRegionRow> findActiveHierarchy(
            @Param("sidoType") RegionType sidoType,
            @Param("sigunguType") RegionType sigunguType
    );
}
