package com.dearhyunji.guest.review.domain;

import java.time.LocalDate;

import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;
import com.dearhyunji.guest.triprequest.service.TripRequestStatusBatch;

public enum ReviewWindow {
    NOT_OPEN,
    OPEN,
    CLOSED;

    public static ReviewWindow of(LocalDate endDate, TripRequestStatus status, LocalDate today) {
        if (!endDate.isBefore(today)) {
            return NOT_OPEN;
        }
        if (status == TripRequestStatus.ENDED || today.isAfter(deadline(endDate))) {
            return CLOSED;
        }
        return OPEN;
    }

    public static LocalDate deadline(LocalDate endDate) {
        return endDate.plusDays(TripRequestStatusBatch.REVIEW_DAYS);
    }
}
