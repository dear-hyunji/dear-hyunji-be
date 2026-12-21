package com.dearhyunji.planner.feed.service.port;

import java.time.LocalDateTime;

/**
 * 이전 페이지 마지막 의뢰서의 위치. DEADLINE은 (autoCloseAt, tripRequestId), LATEST는 tripRequestId만 쓴다.
 */
public record FeedPosition(LocalDateTime autoCloseAt, long tripRequestId) {
}
