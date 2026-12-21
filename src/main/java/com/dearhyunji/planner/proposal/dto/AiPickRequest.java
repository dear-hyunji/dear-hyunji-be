package com.dearhyunji.planner.proposal.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record AiPickRequest(@Schema(description = "의뢰서 ID") String requestId) {
}
