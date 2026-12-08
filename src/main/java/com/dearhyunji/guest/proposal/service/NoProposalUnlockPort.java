package com.dearhyunji.guest.proposal.service;

import java.util.Optional;

import org.springframework.stereotype.Component;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.guest.proposal.domain.UnlockErrorCode;
import com.dearhyunji.guest.proposal.service.port.ProposalUnlockPort;
import com.dearhyunji.guest.proposal.service.port.UnlockTarget;

// Proposal 구현 전 임시 구현. 홍정현 구현이 들어오면 이 클래스는 지운다.
@Component
class NoProposalUnlockPort implements ProposalUnlockPort {

    @Override
    public Optional<UnlockTarget> findUnlockTarget(long proposalId) {
        return Optional.empty();
    }

    @Override
    public UnlockTarget lockForUnlock(long proposalId) {
        throw new ApiException(UnlockErrorCode.PROPOSAL_NOT_FOUND);
    }
}
