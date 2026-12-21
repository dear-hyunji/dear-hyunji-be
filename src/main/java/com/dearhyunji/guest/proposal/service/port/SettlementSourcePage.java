package com.dearhyunji.guest.proposal.service.port;

import java.util.List;

public record SettlementSourcePage(List<SettlementSourceEntry> items, String nextCursor) {

    public SettlementSourcePage {
        items = List.copyOf(items);
    }
}
