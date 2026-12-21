package com.dearhyunji.auth.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

// 계정 = 로그인 단위. 이메일·이름 같은 개인정보는 안 들고, Guest·Planner 프로필이 이 ID를 참조한다.
@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    // 탈퇴는 행을 지우지 않고 시각만 남긴다. 의뢰서·후기·원장이 이 계정을 계속 가리켜야 해서.
    @Column(name = "withdrawn_at")
    private LocalDateTime withdrawnAt;

    protected Account() {
    }

    private Account(LocalDateTime now) {
        this.createdAt = now;
        this.updatedAt = now;
    }

    public static Account create(LocalDateTime now) {
        return new Account(now);
    }

    public void withdraw(LocalDateTime now) {
        if (withdrawnAt == null) {
            this.withdrawnAt = now;
            this.updatedAt = now;
        }
    }

    public boolean isWithdrawn() {
        return withdrawnAt != null;
    }

    public Long getId() {
        return id;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
