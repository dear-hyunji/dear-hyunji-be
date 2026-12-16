package com.dearhyunji.guest.proposal.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.dearhyunji.planner.subscription.domain.PlanType;

@Entity
@Table(name = "unlocks")
public class Unlock {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "guest_profile_id", nullable = false, updatable = false)
    private Long guestProfileId;

    @Column(name = "proposal_id", nullable = false, updatable = false)
    private Long proposalId;

    @Column(name = "proposal_slot_id", updatable = false)
    private Long proposalSlotId;

    @Column(name = "full_proposal_id", updatable = false)
    private Long fullProposalId;

    @Enumerated(EnumType.STRING)
    @Column(name = "scope", nullable = false, length = 10, updatable = false)
    private UnlockScope scope;

    @Column(name = "planner_id", nullable = false, updatable = false)
    private Long plannerId;

    @Column(name = "trip_request_id", nullable = false, updatable = false)
    private Long tripRequestId;

    @Column(name = "price_snapshot", nullable = false, updatable = false)
    private long priceSnapshot;

    @Enumerated(EnumType.STRING)
    @Column(name = "plan_at_unlock", nullable = false, length = 20, updatable = false)
    private PlanType planAtUnlock;

    @Column(name = "fee_rate_bps", nullable = false, updatable = false)
    private int feeRateBps;

    @Column(name = "ledger_entry_id")
    private Long ledgerEntryId;

    @Column(name = "balance_after", nullable = false)
    private long balanceAfter;

    @Column(name = "idempotency_key", nullable = false, length = 100, updatable = false)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false, length = 64, updatable = false)
    private String requestHash;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected Unlock() {
    }

    public static Unlock all(long guestProfileId, long proposalId, long plannerId, long tripRequestId,
            long price, PlanType plan, int feeRateBps, long balanceBefore,
            String idempotencyKey, String requestHash, LocalDateTime now) {
        Unlock unlock = create(guestProfileId, proposalId, plannerId, tripRequestId, price, plan, feeRateBps,
                balanceBefore, idempotencyKey, requestHash, now);
        unlock.fullProposalId = proposalId;
        unlock.scope = UnlockScope.ALL;
        return unlock;
    }

    public static Unlock slot(long guestProfileId, long proposalId, long slotId, long plannerId, long tripRequestId,
            long price, PlanType plan, int feeRateBps, long balanceBefore,
            String idempotencyKey, String requestHash, LocalDateTime now) {
        Unlock unlock = create(guestProfileId, proposalId, plannerId, tripRequestId, price, plan, feeRateBps,
                balanceBefore, idempotencyKey, requestHash, now);
        unlock.proposalSlotId = slotId;
        unlock.scope = UnlockScope.SLOT;
        return unlock;
    }

    private static Unlock create(long guestProfileId, long proposalId, long plannerId, long tripRequestId,
            long price, PlanType plan, int feeRateBps, long balanceBefore,
            String idempotencyKey, String requestHash, LocalDateTime now) {
        if (price < 0) {
            throw new IllegalArgumentException("price must not be negative");
        }
        Unlock unlock = new Unlock();
        unlock.guestProfileId = guestProfileId;
        unlock.proposalId = proposalId;
        unlock.plannerId = plannerId;
        unlock.tripRequestId = tripRequestId;
        unlock.priceSnapshot = price;
        unlock.planAtUnlock = plan;
        unlock.feeRateBps = feeRateBps;
        unlock.balanceAfter = balanceBefore;
        unlock.idempotencyKey = idempotencyKey;
        unlock.requestHash = requestHash;
        unlock.createdAt = now;
        return unlock;
    }

    public void recordSpend(long ledgerEntryId, long balanceAfter) {
        this.ledgerEntryId = ledgerEntryId;
        this.balanceAfter = balanceAfter;
    }

    public boolean matchesRequest(String requestHash) {
        return this.requestHash.equals(requestHash);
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

    public Long getProposalSlotId() {
        return proposalSlotId;
    }

    public UnlockScope getScope() {
        return scope;
    }

    public Long getPlannerId() {
        return plannerId;
    }

    public Long getTripRequestId() {
        return tripRequestId;
    }

    public long getPriceSnapshot() {
        return priceSnapshot;
    }

    public PlanType getPlanAtUnlock() {
        return planAtUnlock;
    }

    public int getFeeRateBps() {
        return feeRateBps;
    }

    public Long getLedgerEntryId() {
        return ledgerEntryId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public long getBalanceAfter() {
        return balanceAfter;
    }
}
