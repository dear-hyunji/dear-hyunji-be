package com.dearhyunji.planner.proposal.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.guest.triprequest.service.port.TripRequestProposalPort;
import com.dearhyunji.planner.proposal.domain.ProposalStatus;
import com.dearhyunji.planner.proposal.repository.ProposalRepository;

/**
 * TripRequest 수정·삭제가 쓰는 Proposal 쪽 Port 구현(states.md 1장).
 * 제출된 제안(SUBMITTED·LOCKED·EXPIRED)이 있으면 의뢰서를 고칠 수 없고,
 * 임시저장은 의뢰서 수정·삭제 트랜잭션에서 함께 지운다(권역 줄이 다시 만들어져 FK가 깨지지 않도록).
 */
@Component
public class ProposalTripRequestAdapter implements TripRequestProposalPort {

    private final ProposalRepository proposalRepository;

    public ProposalTripRequestAdapter(ProposalRepository proposalRepository) {
        this.proposalRepository = proposalRepository;
    }

    @Override
    public long countSubmitted(long tripRequestId) {
        return proposalRepository.countByTripRequestIdAndStatusNot(tripRequestId, ProposalStatus.DRAFT);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void discardDrafts(long tripRequestId) {
        proposalRepository.deleteByTripRequestIdAndStatus(tripRequestId, ProposalStatus.DRAFT);
    }
}
