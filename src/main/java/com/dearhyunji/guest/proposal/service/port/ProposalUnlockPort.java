package com.dearhyunji.guest.proposal.service.port;

import java.util.Optional;

public interface ProposalUnlockPort {

    Optional<UnlockTarget> findUnlockTarget(long proposalId);

    UnlockTarget lockForUnlock(long proposalId);
}
