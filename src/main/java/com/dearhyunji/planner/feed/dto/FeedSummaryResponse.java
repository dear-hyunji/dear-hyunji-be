package com.dearhyunji.planner.feed.dto;

import java.util.List;

/** openCount·zeroProposalCount·libraryCount는 현재 페이지가 아니라 활동 권역 전체 집계다. */
public record FeedSummaryResponse(
        long openCount,
        long zeroProposalCount,
        long libraryCount,
        List<FeedItemResponse> items,
        String nextCursor
) {
}
