package com.dearhyunji.planner.library.service.port;

import java.util.List;

/**
 * Proposal의 AI 장소 추천이 후보를 받는 Port. 보관 해제되지 않은 OPEN 장소만 최근 등록 순으로 준다.
 * 폐업·폐업 의심 장소는 여기서 빠진다(코드가 먼저 거르고 남은 후보만 LLM에 넘긴다).
 */
public interface RecommendablePlaceReader {

    List<RecommendablePlace> findRecommendablePlaces(long plannerId);
}
