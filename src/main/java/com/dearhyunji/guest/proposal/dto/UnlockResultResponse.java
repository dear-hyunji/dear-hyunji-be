package com.dearhyunji.guest.proposal.dto;

import java.util.List;

public record UnlockResultResponse(long spent, long balanceAfter, long fullPriceNow, List<String> unlockedSlotIds) {
}
