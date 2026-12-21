package com.dearhyunji.guest.payment.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(
        name = "payments",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_payments_guest_idempotency_key",
                        columnNames = {"guest_profile_id", "idempotency_key"}),
                @UniqueConstraint(name = "uk_payments_pg_payment_key", columnNames = "pg_payment_key")
        })
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "guest_profile_id", nullable = false, updatable = false)
    private Long guestProfileId;

    @Column(name = "charge_package_id", nullable = false, updatable = false)
    private Long chargePackageId;

    @Column(name = "idempotency_key", nullable = false, updatable = false, length = 100)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false, updatable = false, length = 64)
    private String requestHash;

    @Column(name = "amount_won", nullable = false, updatable = false)
    private long amountWon;

    @Column(name = "stamps", nullable = false, updatable = false)
    private long stamps;

    @Column(name = "bonus_stamps", nullable = false, updatable = false)
    private long bonusStamps;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private PaymentStatus status;

    @Column(name = "pg_payment_key", length = 200)
    private String pgPaymentKey;

    @Column(name = "confirmed_at")
    private LocalDateTime confirmedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected Payment() {
    }

    public static Payment request(Long guestProfileId, ChargePackage chargePackage,
            String idempotencyKey, String requestHash, LocalDateTime now) {
        Payment payment = new Payment();
        payment.guestProfileId = guestProfileId;
        payment.chargePackageId = chargePackage.getId();
        payment.idempotencyKey = idempotencyKey;
        payment.requestHash = requestHash;
        payment.amountWon = chargePackage.getPriceWon();
        payment.stamps = chargePackage.getStamps();
        payment.bonusStamps = chargePackage.getBonusStamps();
        payment.status = PaymentStatus.REQUESTED;
        payment.createdAt = now;
        payment.updatedAt = now;
        return payment;
    }

    public void confirm(String pgPaymentKey, LocalDateTime now) {
        requireOpen();
        this.status = PaymentStatus.CONFIRMED;
        this.pgPaymentKey = pgPaymentKey;
        this.confirmedAt = now;
        this.updatedAt = now;
    }

    public void fail(LocalDateTime now) {
        requireOpen();
        this.status = PaymentStatus.FAILED;
        this.updatedAt = now;
    }

    public void markUnknown(LocalDateTime now) {
        requireOpen();
        this.status = PaymentStatus.UNKNOWN;
        this.updatedAt = now;
    }

    public boolean isOpen() {
        return status == PaymentStatus.REQUESTED || status == PaymentStatus.UNKNOWN;
    }

    public boolean isOpenSince(LocalDateTime before) {
        return isOpen() && updatedAt.isBefore(before);
    }

    public boolean matchesRequest(String requestHash) {
        return this.requestHash.equals(requestHash);
    }

    private void requireOpen() {
        if (!isOpen()) {
            throw new IllegalStateException("payment is already " + status);
        }
    }

    public Long getId() {
        return id;
    }

    public Long getGuestProfileId() {
        return guestProfileId;
    }

    public Long getChargePackageId() {
        return chargePackageId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public long getAmountWon() {
        return amountWon;
    }

    public long getStamps() {
        return stamps;
    }

    public long getBonusStamps() {
        return bonusStamps;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getPgPaymentKey() {
        return pgPaymentKey;
    }

    public LocalDateTime getConfirmedAt() {
        return confirmedAt;
    }
}
