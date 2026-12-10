package com.dearhyunji.guest.proposal.service;

import org.springframework.stereotype.Component;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.guest.proposal.service.port.ProposalSlotPrices;
import com.dearhyunji.guest.proposal.service.port.ProposalSlotPriceReader;

@Component
class NoProposalSlotPriceReader implements ProposalSlotPriceReader {

    @Override
    public ProposalSlotPrices getSlotPrices(long proposalId) {
        throw new ApiException(CommonErrorCode.NOT_FOUND);
    }
}
