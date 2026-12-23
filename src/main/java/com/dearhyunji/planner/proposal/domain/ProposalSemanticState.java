package com.dearhyunji.planner.proposal.domain;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 캐시와 별도로 보존하는 마지막 의미 검증. 실패 응답으로 기존 충돌을 지우지 않는다. */
@Entity
@Table(name = "proposal_semantic_states")
public class ProposalSemanticState {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "planner_id", nullable = false, updatable = false)
    private Long plannerId;

    @Column(name = "trip_request_id", nullable = false, updatable = false)
    private Long tripRequestId;

    @Column(name = "input_hash", nullable = false, length = 64)
    private String inputHash;

    @Column(name = "result_json", nullable = false, columnDefinition = "TEXT")
    private String resultJson;

    @Column(name = "checked_at", nullable = false)
    private LocalDateTime checkedAt;

    protected ProposalSemanticState() {
    }

    public static ProposalSemanticState of(long plannerId, long tripRequestId) {
        ProposalSemanticState state = new ProposalSemanticState();
        state.plannerId = plannerId;
        state.tripRequestId = tripRequestId;
        return state;
    }

    public void checked(String inputHash, String resultJson, Instant checkedAt) {
        this.inputHash = inputHash;
        this.resultJson = resultJson;
        this.checkedAt = LocalDateTime.ofInstant(checkedAt, ZoneOffset.UTC);
    }

    public String getInputHash() {
        return inputHash;
    }

    public String getResultJson() {
        return resultJson;
    }

    public Instant getCheckedAt() {
        return checkedAt.toInstant(ZoneOffset.UTC);
    }
}
