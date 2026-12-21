package com.dearhyunji.guest.triprequest.service.port;

import java.time.LocalDate;

public record ProposalTarget(
        long tripRequestId,
        long tripRequestRegionId,
        long regionId,
        LocalDate startDate,
        LocalDate endDate
) {
}
