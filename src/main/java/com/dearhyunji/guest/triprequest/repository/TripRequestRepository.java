package com.dearhyunji.guest.triprequest.repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.guest.triprequest.domain.TripRequest;
import com.dearhyunji.guest.triprequest.domain.TripRequestRegion;
import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;

// 목록은 id만 먼저 keyset으로 뽑고, 본문은 findAllById + BatchSize로 읽는다.
// 컬렉션 fetch join에 limit을 걸면 메모리에서 잘라서 이렇게 나눔.
public interface TripRequestRepository extends JpaRepository<TripRequest, Long> {

    // 인기순: 조회수 내림차순, 같으면 최신 id 먼저. last 값이 null이면 첫 페이지.
    @Query("""
            select r.id from TripRequest r
            where r.status = :status
              and (:allRegions = true or exists (
                    select 1 from TripRequestRegion g where g.tripRequest = r and g.regionId in :regionIds))
              and (:lastViews is null
                   or r.viewCount < :lastViews
                   or (r.viewCount = :lastViews and r.id < :lastId))
            order by r.viewCount desc, r.id desc
            """)
    List<Long> findFeedIdsByViews(@Param("status") TripRequestStatus status, @Param("allRegions") boolean allRegions,
            @Param("regionIds") Collection<Long> regionIds,
            @Param("lastViews") Long lastViews, @Param("lastId") Long lastId, Limit limit);

    // 최신순: id가 곧 작성 순서(AUTO_INCREMENT)라 id만으로 정렬.
    @Query("""
            select r.id from TripRequest r
            where r.status = :status
              and (:allRegions = true or exists (
                    select 1 from TripRequestRegion g where g.tripRequest = r and g.regionId in :regionIds))
              and (:lastId is null or r.id < :lastId)
            order by r.id desc
            """)
    List<Long> findFeedIdsByLatest(@Param("status") TripRequestStatus status, @Param("allRegions") boolean allRegions,
            @Param("regionIds") Collection<Long> regionIds,
            @Param("lastId") Long lastId, Limit limit);

    @Query("select r.id from TripRequest r where r.guestProfileId = :guestProfileId order by r.id desc")
    List<Long> findIdsByOwner(@Param("guestProfileId") Long guestProfileId);

    @Modifying(clearAutomatically = true)
    @Query("update TripRequest r set r.viewCount = r.viewCount + 1 where r.id = :id")
    int increaseViewCount(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from TripRequest r where r.id = :id")
    Optional<TripRequest> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from TripRequestRegion g where g.id = :rowId and g.tripRequest.id = :tripRequestId")
    Optional<TripRequestRegion> findRegionRowForUpdate(@Param("tripRequestId") Long tripRequestId,
            @Param("rowId") Long rowId);

    @Query("select r.guestProfileId from TripRequest r where r.id = :id")
    Optional<Long> findGuestProfileIdById(@Param("id") Long id);

    @Query("select g.tripRequest.id from TripRequestRegion g where g.id = :tripRequestRegionId")
    Optional<Long> findIdByRegionRowId(@Param("tripRequestRegionId") Long tripRequestRegionId);

    @Modifying(flushAutomatically = true)
    @Query(value = "update trip_requests set source_trip_request_id = null where source_trip_request_id = :id",
            nativeQuery = true)
    int detachCopiesOf(@Param("id") Long id);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update TripRequest r set r.status = :to, r.closedAt = :now, r.updatedAt = :now
            where r.id = :id and r.status = :from
            """)
    int close(@Param("id") Long id, @Param("from") TripRequestStatus from, @Param("to") TripRequestStatus to,
            @Param("now") LocalDateTime now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update TripRequest r set r.status = :to, r.closedAt = :now, r.updatedAt = :now
            where r.guestProfileId = :guestProfileId and r.status = :from
            """)
    int closeAllOf(@Param("guestProfileId") Long guestProfileId, @Param("from") TripRequestStatus from,
            @Param("to") TripRequestStatus to, @Param("now") LocalDateTime now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update TripRequest r set r.status = :to, r.closedAt = :now, r.updatedAt = :now
            where r.status = :from and r.autoCloseAt <= :now
            """)
    int closeDue(@Param("from") TripRequestStatus from, @Param("to") TripRequestStatus to,
            @Param("now") LocalDateTime now);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("""
            update TripRequest r set r.status = :to, r.updatedAt = :now
            where r.status = :from and r.endDate < :endBefore
            """)
    int moveEndedBefore(@Param("from") TripRequestStatus from, @Param("to") TripRequestStatus to,
            @Param("endBefore") LocalDate endBefore, @Param("now") LocalDateTime now);

    @Query("""
            select r.id from TripRequest r
            where r.status = com.dearhyunji.guest.triprequest.domain.TripRequestStatus.OPEN
              and r.autoCloseAt > :now
              and exists (select 1 from TripRequestRegion g where g.tripRequest = r and g.regionId = :regionId)
              and r.guestProfileId <> :ownProfileId
              and r.id not in :excludedIds
              and (:afterCloseAt is null
                   or r.autoCloseAt > :afterCloseAt
                   or (r.autoCloseAt = :afterCloseAt and r.id > :afterId))
            order by r.autoCloseAt, r.id
            """)
    List<Long> findPlannerFeedIdsByDeadline(@Param("regionId") Long regionId, @Param("now") LocalDateTime now,
            @Param("ownProfileId") Long ownProfileId, @Param("excludedIds") Collection<Long> excludedIds,
            @Param("afterCloseAt") LocalDateTime afterCloseAt, @Param("afterId") Long afterId, Limit limit);

    @Query("""
            select r.id from TripRequest r
            where r.status = com.dearhyunji.guest.triprequest.domain.TripRequestStatus.OPEN
              and r.autoCloseAt > :now
              and exists (select 1 from TripRequestRegion g where g.tripRequest = r and g.regionId = :regionId)
              and r.guestProfileId <> :ownProfileId
              and r.id not in :excludedIds
              and (:afterId is null or r.id < :afterId)
            order by r.id desc
            """)
    List<Long> findPlannerFeedIdsByLatest(@Param("regionId") Long regionId, @Param("now") LocalDateTime now,
            @Param("ownProfileId") Long ownProfileId, @Param("excludedIds") Collection<Long> excludedIds,
            @Param("afterId") Long afterId, Limit limit);

    @Query("""
            select r.id from TripRequest r
            where r.status = com.dearhyunji.guest.triprequest.domain.TripRequestStatus.OPEN
              and r.autoCloseAt > :now
              and exists (select 1 from TripRequestRegion g where g.tripRequest = r and g.regionId = :regionId)
              and r.guestProfileId <> :ownProfileId
            """)
    List<Long> findPlannerFeedIds(@Param("regionId") Long regionId, @Param("now") LocalDateTime now,
            @Param("ownProfileId") Long ownProfileId);
}
