package com.dearhyunji.planner.proposal.service.port;

/**
 * 열람 트랜잭션 전용. 제안서 행을 잠가 플래너의 임시저장·다시 제출과 열람을 직렬화하고,
 * 첫 열람이면 제안서를 LOCKED로 바꿔 이후 수정을 막는다(states.md 2장 SUBMITTED → LOCKED).
 */
public interface ProposalUnlockLocker {

    /**
     * 호출자 트랜잭션이 없으면 실패한다(MANDATORY). 열람 원장 기록과 같은 트랜잭션에서 부르며,
     * 잔액 부족 등으로 열람이 실패해 롤백되면 LOCKED 전환도 함께 취소된다.
     * 임시저장만 있거나 없는 제안서는 404 NOT_FOUND, EXPIRED는 409 INVALID_TRANSITION.
     */
    ProposalUnlockTarget lockForUnlock(long proposalId);
}
