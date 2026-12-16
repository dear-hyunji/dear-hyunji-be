package com.dearhyunji.planner.feed.service.port;

import java.util.Collection;
import java.util.List;

/**
 * 현지 홈 의뢰서 피드용 의뢰서 조회. 구현은 TripRequest Owner(조석래).
 * 두 메서드 모두 plannerId 본인이 여행자로 쓴 의뢰서는 뺀다(제출 때 SELF_PROPOSAL로 막히는 것과 같은 기준).
 */
public interface FeedRequestReader {

    /**
     * 여행권역 regionId 줄이 있는 모집 중(OPEN) 의뢰서를 order대로 최대 limit건 돌려준다.
     * after가 있으면 그 위치 다음부터 읽고, excludedIds에 든 의뢰서는 뺀다(이미 제안한 의뢰서 숨기기).
     * 다음 페이지가 있는지는 Consumer가 한 건 더 달라고 해서 판단한다.
     */
    List<FeedRequest> findOpen(long plannerId, long regionId, FeedOrder order, FeedPosition after,
            Collection<Long> excludedIds, int limit);

    /** 여행권역 regionId 줄이 있는 모집 중(OPEN) 의뢰서 ID 전부. 피드 위 모집 중·제안 0건 집계용. */
    List<Long> findOpenIds(long plannerId, long regionId);
}
