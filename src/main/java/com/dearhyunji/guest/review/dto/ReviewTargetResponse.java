package com.dearhyunji.guest.review.dto;

import java.time.LocalDate;

public record ReviewTargetResponse(String proposalId, String title, LocalDate deadline) {
}
