package com.dearhyunji.planner.subscription.domain;

import java.time.LocalDateTime;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "trial_usages")
public class TrialUsage {

    @Id
    @Column(name = "subject_key", nullable = false, updatable = false,
            length = 64, columnDefinition = "CHAR(64)")
    private String subjectKey;

    @Column(name = "used_at", nullable = false, updatable = false)
    private LocalDateTime usedAt;

    protected TrialUsage() {
    }

    private TrialUsage(String subjectKey, LocalDateTime usedAt) {
        if (subjectKey == null || !subjectKey.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("subjectKey must be a SHA-256 hex string");
        }
        this.subjectKey = subjectKey;
        this.usedAt = Objects.requireNonNull(usedAt, "usedAt");
    }

    public static TrialUsage record(String subjectKey, LocalDateTime usedAt) {
        return new TrialUsage(subjectKey, usedAt);
    }
}
