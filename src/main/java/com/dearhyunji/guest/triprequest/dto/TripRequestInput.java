package com.dearhyunji.guest.triprequest.dto;

import java.util.List;

// POST /api/trip-requests 본문. 숫자 칸을 Integer로 받는 이유: 안 보낸 값(null)과 0을 구분하려고.
// purposes는 고른 순서 = 순위. clarifications(AI 되묻기 답)는 F-REQ-02에서 붙인다.
public record TripRequestInput(
        List<TripRegionInput> regions,
        Integer women,
        Integer men,
        List<String> purposes,
        Integer budgetPerPersonWon,
        List<String> excludedTransports,
        String notes) {
}
