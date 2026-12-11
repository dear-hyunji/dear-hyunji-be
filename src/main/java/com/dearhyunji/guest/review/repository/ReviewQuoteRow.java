package com.dearhyunji.guest.review.repository;

import java.time.LocalDate;

public record ReviewQuoteRow(String text, String nickname, int women, int men, LocalDate startDate) {
}
