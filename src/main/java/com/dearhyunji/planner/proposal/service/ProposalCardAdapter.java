package com.dearhyunji.planner.proposal.service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.guest.proposal.service.port.ProposalCard;
import com.dearhyunji.guest.proposal.service.port.ProposalCardReader;
import com.dearhyunji.planner.proposal.domain.Proposal;
import com.dearhyunji.planner.proposal.domain.ProposalStatus;
import com.dearhyunji.planner.proposal.repository.ProposalRepository;
import com.dearhyunji.planner.proposal.repository.ProposalSlotRepository;
import com.dearhyunji.planner.proposal.repository.SlotStats;

/**
 * Unlock의 ProposalCardReader 구현. 열어 본 제안서 목록 카드의 권역·칸 수·가린 칸 수를 쿼리 두 번으로 알려준다.
 * 요청한 ID는 모두 키로 들어간다(null은 무시, 중복은 하나로, 요청 순서 유지).
 * 열어 본 제안서는 항상 제출된 적이 있으므로, 없거나 임시저장인 ID가 하나라도 있으면 전체를 404 NOT_FOUND로 막는다.
 * Unlock 테스트가 이 Port만 바꿔 끼워도 다른 Proposal Port가 남도록 클래스를 따로 둔다.
 */
@Component
public class ProposalCardAdapter implements ProposalCardReader {

    private final ProposalRepository proposalRepository;
    private final ProposalSlotRepository slotRepository;

    public ProposalCardAdapter(ProposalRepository proposalRepository, ProposalSlotRepository slotRepository) {
        this.proposalRepository = proposalRepository;
        this.slotRepository = slotRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, ProposalCard> getProposalCards(Collection<Long> proposalIds) {
        List<Long> ids = proposalIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        Map<Long, Proposal> proposals = proposalRepository.findAllById(ids).stream()
                .filter(proposal -> proposal.getStatus() != ProposalStatus.DRAFT)
                .collect(Collectors.toMap(Proposal::getId, Function.identity()));
        if (proposals.size() != ids.size()) {
            throw new ApiException(CommonErrorCode.NOT_FOUND);
        }
        Map<Long, SlotStats> stats = slotRepository.findSlotStats(ids).stream()
                .collect(Collectors.toMap(SlotStats::proposalId, Function.identity()));

        Map<Long, ProposalCard> cards = new LinkedHashMap<>();
        for (Long id : ids) {
            SlotStats slot = stats.getOrDefault(id, SlotStats.empty(id));
            cards.put(id, new ProposalCard(proposals.get(id).getRegionId(),
                    Math.toIntExact(slot.slotCount()), Math.toIntExact(slot.blindCount())));
        }
        return cards;
    }
}
