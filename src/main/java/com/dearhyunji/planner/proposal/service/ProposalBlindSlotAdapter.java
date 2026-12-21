package com.dearhyunji.planner.proposal.service;

import java.util.List;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.guest.proposal.service.port.ProposalBlindSlotReader;
import com.dearhyunji.planner.proposal.domain.ProposalSlot;
import com.dearhyunji.planner.proposal.domain.ProposalStatus;
import com.dearhyunji.planner.proposal.repository.ProposalRepository;
import com.dearhyunji.planner.proposal.repository.ProposalSlotRepository;

/**
 * Unlock의 ProposalBlindSlotReader 구현. 전체 열기 응답(unlockedSlotIds)과 같은 키 재요청 응답에 쓰는
 * 가린 칸 ID를 Day·순서대로 공유 잠금으로 읽어 돌려준다.
 * Unlock 테스트가 이 Port만 mock으로 바꿔도 lockForUnlock 등 다른 Proposal Port가 남도록 클래스를 따로 둔다.
 */
@Component
public class ProposalBlindSlotAdapter implements ProposalBlindSlotReader {

    private final ProposalRepository proposalRepository;
    private final ProposalSlotRepository slotRepository;

    public ProposalBlindSlotAdapter(ProposalRepository proposalRepository, ProposalSlotRepository slotRepository) {
        this.proposalRepository = proposalRepository;
        this.slotRepository = slotRepository;
    }

    /**
     * 열람 뒤 여행이 끝나 EXPIRED가 된 제안서도 재요청 응답을 돌려줘야 하므로 제출된 적 있으면 모두 허용한다.
     * 임시저장만 있거나 없는 제안서는 404 NOT_FOUND.
     */
    @Override
    @Transactional(readOnly = true)
    public List<Long> getBlindSlotIds(long proposalId) {
        proposalRepository.findById(proposalId)
                .filter(proposal -> proposal.getStatus() != ProposalStatus.DRAFT)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        return slotRepository.findBlindSlotsForShare(proposalId).stream().map(ProposalSlot::getId).toList();
    }
}
