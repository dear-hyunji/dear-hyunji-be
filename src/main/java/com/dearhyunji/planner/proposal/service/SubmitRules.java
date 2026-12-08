package com.dearhyunji.planner.proposal.service;

import java.util.ArrayList;
import java.util.List;

import com.dearhyunji.planner.proposal.domain.DraftContent;

/**
 * 제출 전에 코드로 판정하는 구조 규칙. 위반이 하나라도 있으면 422 VALIDATION_FAILED.
 * 휴무·운영 정보·예산·이동수단 규칙은 F-VER-01 규칙 검증에서 더한다.
 */
final class SubmitRules {

    private SubmitRules() {
    }

    static List<String> problems(DraftContent content) {
        List<String> problems = new ArrayList<>();
        for (DraftContent.Day day : content.days()) {
            if (day.items().isEmpty()) {
                problems.add("Day " + day.day() + "이 비어 있어요. 모든 날을 채워야 제출돼요.");
            }
        }
        int blindSum = content.blindPriceSum();
        if (content.fullPrice() > blindSum) {
            problems.add("전체 열기 가격은 칸별 합계(" + blindSum + "도장) 이하여야 해요.");
        }
        return problems;
    }
}
