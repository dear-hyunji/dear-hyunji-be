package com.dearhyunji.planner.proposal.domain;

/** states.md 2장. DRAFT는 게스트에게 보이지 않고, LOCKED·EXPIRED는 더 이상 고칠 수 없다. */
public enum ProposalStatus {
    DRAFT,
    SUBMITTED,
    LOCKED,
    EXPIRED;

    public boolean isEditable() {
        return this == DRAFT || this == SUBMITTED;
    }
}
