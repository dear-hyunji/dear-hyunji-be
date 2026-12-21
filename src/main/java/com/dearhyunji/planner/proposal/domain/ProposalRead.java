package com.dearhyunji.planner.proposal.domain;

import java.io.Serializable;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** 여행자가 제안서 상세를 처음 연 기록. 받은 제안서 목록의 안 읽음 표시에 쓴다. */
@Entity
@Table(name = "proposal_reads")
@IdClass(ProposalRead.Key.class)
public class ProposalRead {

    @Id
    @Column(name = "guest_profile_id", nullable = false, updatable = false)
    private Long guestProfileId;

    @Id
    @Column(name = "proposal_id", nullable = false, updatable = false)
    private Long proposalId;

    @Column(name = "read_at", nullable = false, updatable = false)
    private LocalDateTime readAt;

    protected ProposalRead() {
    }

    public static ProposalRead of(long guestProfileId, long proposalId, LocalDateTime now) {
        ProposalRead read = new ProposalRead();
        read.guestProfileId = guestProfileId;
        read.proposalId = proposalId;
        read.readAt = now;
        return read;
    }

    public Long getGuestProfileId() {
        return guestProfileId;
    }

    public Long getProposalId() {
        return proposalId;
    }

    public LocalDateTime getReadAt() {
        return readAt;
    }

    public record Key(Long guestProfileId, Long proposalId) implements Serializable {

        public Key() {
            this(null, null);
        }
    }
}
