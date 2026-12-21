package com.dearhyunji.guest.proposal.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.guest.proposal.domain.UnlockScope;
import com.dearhyunji.guest.proposal.repository.UnlockRepository;
import com.dearhyunji.guest.proposal.service.port.UnlockSummary;
import com.dearhyunji.guest.proposal.service.port.UnlockSummaryReader;

/**
 * 받은 제안서 목록(Proposal)의 fullPriceNow·안 읽음 판단용. 칸 열기 도장 합은 열람 차감 계산(sumPrice)과 같은 기준이다.
 * 다른 Unlock Port를 mock으로 바꿔도 남도록 UnlockService와 따로 둔다.
 */
@Component
public class UnlockSummaryAdapter implements UnlockSummaryReader {

    private final UnlockRepository unlockRepository;

    public UnlockSummaryAdapter(UnlockRepository unlockRepository) {
        this.unlockRepository = unlockRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, UnlockSummary> summarizeUnlocks(long guestProfileId, List<Long> proposalIds) {
        if (proposalIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, UnlockSummary> summaries = new HashMap<>();
        proposalIds.forEach(id -> summaries.put(id, UnlockSummary.NONE));
        for (Object[] row : unlockRepository.summarizeByProposal(guestProfileId, Set.copyOf(proposalIds))) {
            long proposalId = (Long) row[0];
            UnlockScope scope = (UnlockScope) row[1];
            long count = (Long) row[2];
            long paid = ((Number) row[3]).longValue();
            UnlockSummary current = summaries.get(proposalId);
            summaries.put(proposalId, scope == UnlockScope.ALL
                    ? new UnlockSummary(true, current.slotCount(), current.slotPaid())
                    : new UnlockSummary(current.allUnlocked(), count, paid));
        }
        return summaries;
    }
}
