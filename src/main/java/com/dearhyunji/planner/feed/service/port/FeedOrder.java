package com.dearhyunji.planner.feed.service.port;

public enum FeedOrder {
    /** 마감 임박순: autoCloseAt 오름차순, 같으면 id 오름차순. */
    DEADLINE,
    /** 최신순: id 내림차순. */
    LATEST
}
