package com.dearhyunji.guest.proposal.service.port;

import java.util.List;
import java.util.Map;

public interface UnlockSummaryReader {

    /** 요청한 제안서 ID는 모두 키로 들어가고, 연 적이 없으면 {@link UnlockSummary#NONE}. 쿼리 한 번으로 읽는다. */
    Map<Long, UnlockSummary> summarizeUnlocks(long guestProfileId, List<Long> proposalIds);
}
