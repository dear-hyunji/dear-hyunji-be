package com.dearhyunji.guest.payment.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "charge_packages")
public class ChargePackage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "stamps", nullable = false)
    private long stamps;

    @Column(name = "bonus_stamps", nullable = false)
    private long bonusStamps;

    @Column(name = "price_won", nullable = false)
    private long priceWon;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    protected ChargePackage() {
    }

    public Long getId() {
        return id;
    }

    public long getStamps() {
        return stamps;
    }

    public long getBonusStamps() {
        return bonusStamps;
    }

    public long getPriceWon() {
        return priceWon;
    }

    public boolean isActive() {
        return active;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }
}
