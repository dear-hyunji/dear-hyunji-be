package com.dearhyunji.planner.feed.service.port;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 피드 카드 한 장의 의뢰서 정보.
 *
 * @param startDate  요청한 여행권역 줄의 시작일(의뢰서 전체 기간이 아님)
 * @param endDate    요청한 여행권역 줄의 종료일
 * @param purposes   목적 라벨, 여행자가 고른 순서대로
 * @param mustKeep   꼭 지켜 달라는 조건. 상세 응답의 tags(예: "렌터카 안 탐") 다음에
 *                   AI 되묻기로 확정한 조건("원문 → 답")을 이어 붙인 것
 * @param autoCloseAt 자동 마감 시각(Asia/Seoul)
 */
public record FeedRequest(
        long tripRequestId,
        LocalDate startDate,
        LocalDate endDate,
        int women,
        int men,
        int budgetPerPersonWon,
        List<String> purposes,
        List<String> mustKeep,
        String notes,
        LocalDateTime autoCloseAt
) {
}
