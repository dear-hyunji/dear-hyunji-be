package com.dearhyunji.guest.triprequest.service.port;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import com.dearhyunji.guest.triprequest.domain.Transport;
import com.dearhyunji.guest.triprequest.domain.TripPurpose;
import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;

public record TripRequestView(
        long tripRequestId,
        long tripRequestRegionId,
        long regionId,
        LocalDate regionStartDate,
        LocalDate regionEndDate,
        TripRequestStatus status,
        LocalDateTime autoCloseAt,
        int women,
        int men,
        int budgetPerPersonWon,
        List<TripPurpose> purposes,
        Set<Transport> excludedTransports,
        String notes,
        List<TripClarificationView> clarifications
) {

    public TripRequestView {
        purposes = List.copyOf(purposes);
        excludedTransports = Set.copyOf(excludedTransports);
        clarifications = List.copyOf(clarifications);
    }
}
