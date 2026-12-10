package com.dearhyunji.planner.proposal.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.guest.proposal.service.port.ProposalSlotPriceReader;
import com.dearhyunji.guest.proposal.service.port.ProposalSlotPrices;
import com.dearhyunji.guest.proposal.service.port.ProposalSlotPrices.BlindSlotPrice;
import com.dearhyunji.planner.proposal.domain.Proposal;
import com.dearhyunji.planner.proposal.domain.ProposalStatus;
import com.dearhyunji.planner.proposal.repository.ProposalRepository;
import com.dearhyunji.planner.proposal.repository.ProposalSlotRepository;

/**
 * Unlock의 ProposalSlotPriceReader 구현. 칸 하나 열기 가격 계산과 같은 키 재요청 응답에 쓰는
 * 제출본의 전체 열기 가격과 가린 칸 가격을 Day·순서대로 잠금 없이 알려준다.
 * Unlock 테스트가 이 Port만 바꿔 끼워도 다른 Proposal Port가 남도록 클래스를 따로 둔다.
 */
@Component
public class ProposalSlotPriceAdapter implements ProposalSlotPriceReader {

    private final ProposalRepository proposalRepository;
    private final ProposalSlotRepository slotRepository;

    public ProposalSlotPriceAdapter(ProposalRepository proposalRepository, ProposalSlotRepository slotRepository) {
        this.proposalRepository = proposalRepository;
        this.slotRepository = slotRepository;
    }

    /**
     * 여행이 끝나 EXPIRED가 된 제안서도 같은 키 재요청 응답을 줘야 하므로 제출된 적이 있으면 모두 허용한다.
     * 임시저장만 있거나 없는 제안서는 404 NOT_FOUND.
     */
    @Override
    @Transactional(readOnly = true)
    public ProposalSlotPrices getSlotPrices(long proposalId) {
        Proposal proposal = proposalRepository.findById(proposalId)
                .filter(found -> found.getStatus() != ProposalStatus.DRAFT)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        return new ProposalSlotPrices(proposal.getFullPrice(),
                slotRepository.findByProposalIdAndBlindTrueOrderByDayNoAscSortOrderAsc(proposalId).stream()
                        .map(slot -> new BlindSlotPrice(slot.getId(), slot.getPrice()))
                        .toList());
    }
}
