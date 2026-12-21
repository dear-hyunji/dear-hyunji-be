package com.dearhyunji.guest.review.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.dearhyunji.common.exception.ApiException;

@Entity
@Table(name = "reviews")
public class Review {

    public static final int MAX_TEXT_LENGTH = 200;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "guest_profile_id", nullable = false, updatable = false)
    private Long guestProfileId;

    @Column(name = "proposal_id", nullable = false, updatable = false)
    private Long proposalId;

    @Column(name = "planner_id", nullable = false, updatable = false)
    private Long plannerId;

    @Column(name = "trip_request_id", nullable = false, updatable = false)
    private Long tripRequestId;

    @Column(name = "score", nullable = false, updatable = false)
    private int score;

    @Column(name = "text", nullable = false, length = MAX_TEXT_LENGTH, updatable = false)
    private String text;

    @Column(name = "score_month", updatable = false)
    private LocalDate scoreMonth;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Review() {
    }

    public static Review write(long guestProfileId, long proposalId, long plannerId, long tripRequestId,
            Integer score, String text, boolean counted, LocalDateTime now) {
        if (score == null || score < 0 || score > 100 || score % 5 != 0) {
            throw new ApiException(ReviewErrorCode.INVALID_SCORE);
        }
        String clean = text == null ? "" : text.strip();
        if (clean.length() > MAX_TEXT_LENGTH) {
            throw new ApiException(ReviewErrorCode.REVIEW_TEXT_TOO_LONG);
        }
        Review review = new Review();
        review.guestProfileId = guestProfileId;
        review.proposalId = proposalId;
        review.plannerId = plannerId;
        review.tripRequestId = tripRequestId;
        review.score = score;
        review.text = clean;
        review.scoreMonth = counted ? now.toLocalDate().withDayOfMonth(1) : null;
        review.createdAt = now;
        return review;
    }

    public Long getId() {
        return id;
    }

    public Long getGuestProfileId() {
        return guestProfileId;
    }

    public Long getProposalId() {
        return proposalId;
    }

    public Long getPlannerId() {
        return plannerId;
    }

    public int getScore() {
        return score;
    }

    public String getText() {
        return text;
    }

    public LocalDate getScoreMonth() {
        return scoreMonth;
    }

    public boolean isCounted() {
        return scoreMonth != null;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
