package com.dearhyunji.planner.library.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.planner.library.domain.LibraryPlaceStatus;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.library.domain.PlaceLibraryItem;

public interface PlaceLibraryItemRepository extends JpaRepository<PlaceLibraryItem, Long> {

    @EntityGraph(attributePaths = "closedDays")
    Optional<PlaceLibraryItem> findByPlannerIdAndKakaoPlaceId(Long plannerId, String kakaoPlaceId);

    @EntityGraph(attributePaths = "closedDays")
    Optional<PlaceLibraryItem> findByIdAndPlannerIdAndArchivedAtIsNull(Long id, Long plannerId);

    @EntityGraph(attributePaths = "closedDays")
    @Query("""
            select p from PlaceLibraryItem p
            where p.plannerId = :plannerId
              and p.archivedAt is null
              and (:category is null or p.category = :category)
              and (:status is null or p.status = :status)
            order by p.id desc
            """)
    List<PlaceLibraryItem> findAllActive(
            @Param("plannerId") Long plannerId,
            @Param("category") PlaceCategory category,
            @Param("status") LibraryPlaceStatus status);

    @EntityGraph(attributePaths = "closedDays")
    List<PlaceLibraryItem> findByPlannerIdAndIdInAndArchivedAtIsNull(Long plannerId, Collection<Long> ids);

    long countByPlannerIdAndArchivedAtIsNull(Long plannerId);

    @Query("select p.id from PlaceLibraryItem p where p.archivedAt is null order by p.id")
    List<Long> findActiveIds();
}
