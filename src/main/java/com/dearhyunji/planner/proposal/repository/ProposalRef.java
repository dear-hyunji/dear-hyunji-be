package com.dearhyunji.planner.proposal.repository;

/**
 * 제안서를 잠그기 전에 어떤 권역 줄인지만 알아내는 가벼운 조회 결과.
 * 엔티티로 먼저 읽으면 같은 영속성 컨텍스트의 잠금 조회가 오래된 상태를 돌려주므로 ID만 읽는다.
 */
public record ProposalRef(Long id, Long tripRequestRegionId, Long regionId) {
}
