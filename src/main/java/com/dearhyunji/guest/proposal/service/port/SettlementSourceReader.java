package com.dearhyunji.guest.proposal.service.port;

import java.time.LocalDate;

public interface SettlementSourceReader {

    int MAX_SIZE = 1000;

    SettlementSourcePage getSettlementSourceEntries(long plannerId, LocalDate settlementDate, String cursor, int size);
}
