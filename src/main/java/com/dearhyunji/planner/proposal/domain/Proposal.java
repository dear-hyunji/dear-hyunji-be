package com.dearhyunji.planner.proposal.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 의뢰서 권역 한 줄에 대한 플래너의 제안서.
 * draftContent는 작업본(JSON)이고 게스트에게 보이는 제출본은 ProposalSlot 행이다.
 * 제출한 제안서를 고쳐 임시저장해도 다시 제출하기 전까지 제출본은 바뀌지 않는다.
 */
@Entity
@Table(name = "proposals")
public class Proposal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "planner_id", nullable = false, updatable = false)
    private Long plannerId;

    @Column(name = "trip_request_id", nullable = false, updatable = false)
    private Long tripRequestId;

    @Column(name = "trip_request_region_id", nullable = false, updatable = false)
    private Long tripRequestRegionId;

    @Column(name = "region_id", nullable = false, updatable = false)
    private Long regionId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ProposalStatus status;

    @Column(name = "full_price", nullable = false)
    private int fullPrice;

    // @Lob을 쓰지 않는다: H2(MySQL 모드)는 LONGTEXT를 VARCHAR로 보고, MySQL은 이름(longtext)으로 검증을 통과한다.
    @Column(name = "draft_content", nullable = false, columnDefinition = "LONGTEXT")
    private String draftContent;

    @Column(name = "first_submitted_at")
    private LocalDateTime firstSubmittedAt;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "locked_at")
    private LocalDateTime lockedAt;

    // 맞춤순 점수(0~100). 제출할 때 매기고, 이 컬럼 전에 제출한 제안서는 목록을 처음 볼 때 채운다(NULL일 수 있음).
    @Column(name = "fit_score")
    private Integer fitScore;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected Proposal() {
    }

    private Proposal(long plannerId, long tripRequestId, long tripRequestRegionId, long regionId,
            String draftContent, LocalDateTime now) {
        this.plannerId = plannerId;
        this.tripRequestId = tripRequestId;
        this.tripRequestRegionId = tripRequestRegionId;
        this.regionId = regionId;
        this.status = ProposalStatus.DRAFT;
        this.draftContent = draftContent;
        this.fullPrice = 0;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Proposal draft(long plannerId, long tripRequestId, long tripRequestRegionId, long regionId,
            String draftContent, LocalDateTime now) {
        return new Proposal(plannerId, tripRequestId, tripRequestRegionId, regionId, draftContent, now);
    }

    /** 작업본만 바꾼다. 제출된 제안서여도 다시 제출하기 전까지 게스트에게 보이는 내용은 그대로다. */
    public void saveDraft(String draftContent, LocalDateTime now) {
        requireEditable();
        this.draftContent = draftContent;
        this.updatedAt = now;
    }

    /** 작업본을 제출본으로 확정하고 맞춤순 점수를 새로 남긴다. 칸 행 교체는 호출자가 같은 트랜잭션에서 한다. */
    public void submit(String draftContent, int fullPrice, int fitScore, LocalDateTime now) {
        requireEditable();
        this.draftContent = draftContent;
        this.fullPrice = fullPrice;
        this.fitScore = fitScore;
        this.status = ProposalStatus.SUBMITTED;
        if (firstSubmittedAt == null) {
            this.firstSubmittedAt = now;
        }
        this.submittedAt = now;
        this.updatedAt = now;
    }

    /**
     * 첫 열람에서 SUBMITTED를 LOCKED로 바꾼다. 이미 LOCKED면 그대로 둔다.
     *
     * @return 이번에 LOCKED가 됐는지
     */
    public boolean lockByUnlock(LocalDateTime now) {
        if (status == ProposalStatus.LOCKED) {
            return false;
        }
        if (status != ProposalStatus.SUBMITTED) {
            throw new IllegalStateException("only submitted proposal can be unlocked: " + status);
        }
        this.status = ProposalStatus.LOCKED;
        this.lockedAt = now;
        this.updatedAt = now;
        return true;
    }

    private void requireEditable() {
        if (!status.isEditable()) {
            throw new IllegalStateException("proposal is locked: " + status);
        }
    }

    public Long getId() {
        return id;
    }

    public Long getPlannerId() {
        return plannerId;
    }

    public Long getTripRequestId() {
        return tripRequestId;
    }

    public Long getTripRequestRegionId() {
        return tripRequestRegionId;
    }

    public Long getRegionId() {
        return regionId;
    }

    public ProposalStatus getStatus() {
        return status;
    }

    public int getFullPrice() {
        return fullPrice;
    }

    public String getDraftContent() {
        return draftContent;
    }

    public LocalDateTime getFirstSubmittedAt() {
        return firstSubmittedAt;
    }

    public LocalDateTime getSubmittedAt() {
        return submittedAt;
    }

    public LocalDateTime getLockedAt() {
        return lockedAt;
    }

    public Integer getFitScore() {
        return fitScore;
    }
}
