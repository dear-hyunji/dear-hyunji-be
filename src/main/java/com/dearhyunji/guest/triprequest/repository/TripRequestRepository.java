package com.dearhyunji.guest.triprequest.repository;

import java.util.List;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.guest.triprequest.domain.TripRequest;
import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;

// 목록은 id만 먼저 keyset으로 뽑고, 본문은 findAllById + BatchSize로 읽는다.
// 컬렉션 fetch join에 limit을 걸면 메모리에서 잘라서 이렇게 나눔.
public interface TripRequestRepository extends JpaRepository<TripRequest, Long> {

    // 인기순: 조회수 내림차순, 같으면 최신 id 먼저. last 값이 null이면 첫 페이지.
    @Query("""
            select r.id from TripRequest r
            where r.status = :status
              and (:regionId is null or exists (
                    select 1 from TripRequestRegion g where g.tripRequest = r and g.regionId = :regionId))
              and (:lastViews is null
                   or r.viewCount < :lastViews
                   or (r.viewCount = :lastViews and r.id < :lastId))
            order by r.viewCount desc, r.id desc
            """)
    List<Long> findFeedIdsByViews(@Param("status") TripRequestStatus status, @Param("regionId") Long regionId,
            @Param("lastViews") Long lastViews, @Param("lastId") Long lastId, Limit limit);

    // 최신순: id가 곧 작성 순서(AUTO_INCREMENT)라 id만으로 정렬.
    @Query("""
            select r.id from TripRequest r
            where r.status = :status
              and (:regionId is null or exists (
                    select 1 from TripRequestRegion g where g.tripRequest = r and g.regionId = :regionId))
              and (:lastId is null or r.id < :lastId)
            order by r.id desc
            """)
    List<Long> findFeedIdsByLatest(@Param("status") TripRequestStatus status, @Param("regionId") Long regionId,
            @Param("lastId") Long lastId, Limit limit);

    @Query("select r.id from TripRequest r where r.guestProfileId = :guestProfileId order by r.id desc")
    List<Long> findIdsByOwner(@Param("guestProfileId") Long guestProfileId);

    @Modifying(clearAutomatically = true)
    @Query("update TripRequest r set r.viewCount = r.viewCount + 1 where r.id = :id")
    int increaseViewCount(@Param("id") Long id);
}
