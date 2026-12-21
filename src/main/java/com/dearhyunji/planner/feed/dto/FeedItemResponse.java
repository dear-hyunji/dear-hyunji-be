package com.dearhyunji.planner.feed.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import com.dearhyunji.planner.profile.dto.PlannerRegionResponse;

public record FeedItemResponse(
        String id,
        PlannerRegionResponse region,
        LocalDate startDate,
        LocalDate endDate,
        int women,
        int men,
        int budgetPerPersonWon,
        List<String> purposes,
        List<String> mustKeep,
        String notes,
        long proposalCount,
        OffsetDateTime deadline,
        boolean urgent,
        String myProposalId
) {
}
