package com.dearhyunji.planner.subscription.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "subscription_products")
public class SubscriptionProduct {

    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "plan_type", nullable = false, updatable = false, length = 20)
    private PlanType planType;

    @Column(name = "monthly_price_won", nullable = false)
    private long monthlyPriceWon;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected SubscriptionProduct() {
    }

    public long getMonthlyPriceWon() {
        return monthlyPriceWon;
    }

    public boolean isActive() {
        return active;
    }
}
