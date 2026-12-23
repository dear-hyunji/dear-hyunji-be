package com.dearhyunji.guest.proposal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.common.idempotency.IdempotencyErrorCode;
import com.dearhyunji.common.idempotency.IdempotencyKey;
import com.dearhyunji.common.security.SecurityErrorCode;
import com.dearhyunji.guest.profile.domain.GuestProfileErrorCode;
import com.dearhyunji.guest.profile.service.port.GuestProfileReader;
import com.dearhyunji.guest.profile.service.port.GuestProfileSnapshot;
import com.dearhyunji.guest.proposal.domain.Unlock;
import com.dearhyunji.guest.proposal.domain.UnlockErrorCode;
import com.dearhyunji.guest.proposal.domain.UnlockScope;
import com.dearhyunji.guest.proposal.dto.UnlockResultResponse;
import com.dearhyunji.guest.proposal.repository.UnlockRepository;
import com.dearhyunji.guest.proposal.service.port.ProposalBlindSlotReader;
import com.dearhyunji.guest.proposal.service.port.ProposalSlotPriceReader;
import com.dearhyunji.guest.proposal.service.port.ProposalSlotPrices;
import com.dearhyunji.guest.proposal.service.port.ProposalSlotPrices.BlindSlotPrice;
import com.dearhyunji.guest.proposal.service.port.UnlockReader;
import com.dearhyunji.guest.proposal.service.port.UnlockedSlots;
import com.dearhyunji.guest.triprequest.domain.TripRequest;
import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;
import com.dearhyunji.guest.triprequest.repository.TripRequestRepository;
import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.service.SpendResult;
import com.dearhyunji.guest.wallet.service.WalletLedgerService;
import com.dearhyunji.planner.proposal.service.port.ProposalUnlockLocker;
import com.dearhyunji.planner.proposal.service.port.ProposalUnlockTarget;
import com.dearhyunji.planner.subscription.service.port.PlanSnapshot;
import com.dearhyunji.planner.subscription.service.port.SubscriptionSnapshotReader;

@Service
public class UnlockService implements UnlockReader {

    private final UnlockRepository unlockRepository;
    private final GuestProfileReader guestProfileReader;
    private final TripRequestRepository tripRequestRepository;
    private final WalletLedgerService walletLedgerService;
    private final ProposalUnlockLocker proposalLocker;
    private final ProposalBlindSlotReader blindSlotReader;
    private final ProposalSlotPriceReader slotPriceReader;
    private final SubscriptionSnapshotReader subscriptionReader;
    private final TransactionTemplate readTransaction;
    private final TransactionTemplate writeTransaction;
    private final Clock clock;

    public UnlockService(UnlockRepository unlockRepository,
            GuestProfileReader guestProfileReader,
            TripRequestRepository tripRequestRepository,
            WalletLedgerService walletLedgerService,
            ProposalUnlockLocker proposalLocker,
            ProposalBlindSlotReader blindSlotReader,
            ProposalSlotPriceReader slotPriceReader,
            SubscriptionSnapshotReader subscriptionReader,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this.unlockRepository = unlockRepository;
        this.guestProfileReader = guestProfileReader;
        this.tripRequestRepository = tripRequestRepository;
        this.walletLedgerService = walletLedgerService;
        this.proposalLocker = proposalLocker;
        this.blindSlotReader = blindSlotReader;
        this.slotPriceReader = slotPriceReader;
        this.subscriptionReader = subscriptionReader;
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setReadOnly(true);
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    public UnlockResultResponse unlockAll(long accountId, IdempotencyKey key, long proposalId) {
        long guestProfileId = guestProfileId(accountId);
        String requestHash = IdempotencyKey.requestHash("scope=ALL&proposalId=" + proposalId);
        return execute(guestProfileId, key, requestHash,
                () -> unlockAllLocked(guestProfileId, key, proposalId, requestHash));
    }

    public UnlockResultResponse unlockSlot(long accountId, IdempotencyKey key, long proposalId, long slotId) {
        long guestProfileId = guestProfileId(accountId);
        String requestHash = IdempotencyKey.requestHash(
                "scope=SLOT&proposalId=" + proposalId + "&slotId=" + slotId);
        return execute(guestProfileId, key, requestHash,
                () -> unlockSlotLocked(guestProfileId, key, proposalId, slotId, requestHash));
    }

    private UnlockResultResponse execute(long guestProfileId, IdempotencyKey key, String requestHash,
            Supplier<UnlockResultResponse> unlock) {
        try {
            return writeTransaction.execute(status -> unlock.get());
        } catch (DataIntegrityViolationException raced) {
            return readTransaction.execute(status -> unlockRepository
                    .findByGuestProfileIdAndIdempotencyKey(guestProfileId, key.value())
                    .map(existing -> replay(existing, requestHash))
                    .orElseThrow(() -> new ApiException(UnlockErrorCode.ALREADY_UNLOCKED)));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public UnlockedSlots getUnlockedSlots(long guestProfileId, long proposalId) {
        return unlockedSlots(unlockRepository.findByGuestProfileIdAndProposalId(guestProfileId, proposalId));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, UnlockedSlots> getUnlockedSlots(long guestProfileId, Collection<Long> proposalIds) {
        if (proposalIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<Unlock>> byProposal = unlockRepository
                .findByGuestProfileIdAndProposalIdIn(guestProfileId, Set.copyOf(proposalIds)).stream()
                .collect(Collectors.groupingBy(Unlock::getProposalId));
        Map<Long, UnlockedSlots> result = new HashMap<>();
        proposalIds.forEach(id -> result.put(id, unlockedSlots(byProposal.getOrDefault(id, List.of()))));
        return result;
    }

    private static UnlockedSlots unlockedSlots(List<Unlock> unlocks) {
        boolean all = unlocks.stream().anyMatch(unlock -> unlock.getScope() == UnlockScope.ALL);
        Set<Long> slotIds = unlocks.stream()
                .filter(unlock -> unlock.getScope() == UnlockScope.SLOT)
                .map(Unlock::getProposalSlotId)
                .collect(Collectors.toSet());
        return new UnlockedSlots(all, slotIds);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Long> countUnlocks(List<Long> proposalIds) {
        if (proposalIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> counts = new HashMap<>();
        proposalIds.forEach(id -> counts.put(id, 0L));
        unlockRepository.countGuestsByProposal(Set.copyOf(proposalIds))
                .forEach(row -> counts.put((Long) row[0], (Long) row[1]));
        return counts;
    }

    private UnlockResultResponse unlockAllLocked(long guestProfileId, IdempotencyKey key, long proposalId,
            String requestHash) {
        walletLedgerService.lock(guestProfileId);
        var existing = unlockRepository.findByGuestProfileIdAndIdempotencyKey(guestProfileId, key.value());
        if (existing.isPresent()) {
            return replay(existing.get(), requestHash);
        }
        if (unlockRepository.existsByGuestProfileIdAndProposalIdAndScope(guestProfileId, proposalId,
                UnlockScope.ALL)) {
            throw new ApiException(UnlockErrorCode.ALREADY_UNLOCKED);
        }

        ProposalUnlockTarget target = proposalLocker.lockForUnlock(proposalId);
        requireUnlockable(guestProfileId, target.tripRequestId());

        long slotPaid = unlockRepository.sumPrice(guestProfileId, proposalId, UnlockScope.SLOT);
        long price = Math.max(0, target.fullPriceOriginal() - slotPaid);
        PlanSnapshot plan = subscriptionReader.getSubscriptionSnapshot(target.plannerId());
        long balanceBefore = walletLedgerService.balance(guestProfileId).total();

        Unlock unlock = unlockRepository.saveAndFlush(Unlock.all(guestProfileId, proposalId, target.plannerId(),
                target.tripRequestId(), price, plan.plan(), plan.feeRateBps(), balanceBefore, key.value(),
                requestHash, LocalDateTime.now(clock)));
        if (price > 0) {
            SpendResult spent = walletLedgerService.spend(guestProfileId, LedgerKind.UNLOCK_ALL, price,
                    unlock.getId());
            unlock.recordSpend(spent.ledgerEntryId(), spent.balanceAfter().total());
        }
        return result(unlock, blindSlotReader.getBlindSlotIds(proposalId));
    }

    private UnlockResultResponse unlockSlotLocked(long guestProfileId, IdempotencyKey key, long proposalId,
            long slotId, String requestHash) {
        walletLedgerService.lock(guestProfileId);
        var existing = unlockRepository.findByGuestProfileIdAndIdempotencyKey(guestProfileId, key.value());
        if (existing.isPresent()) {
            return replay(existing.get(), requestHash);
        }
        if (unlockRepository.existsByGuestProfileIdAndProposalIdAndScope(guestProfileId, proposalId,
                UnlockScope.ALL)
                || unlockRepository.existsByGuestProfileIdAndProposalSlotId(guestProfileId, slotId)) {
            throw new ApiException(UnlockErrorCode.ALREADY_UNLOCKED);
        }

        ProposalUnlockTarget target = proposalLocker.lockForUnlock(proposalId);
        requireUnlockable(guestProfileId, target.tripRequestId());
        BlindSlotPrice slot = slotPriceReader.getSlotPrices(proposalId).find(slotId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));

        long slotPaid = unlockRepository.sumPrice(guestProfileId, proposalId, UnlockScope.SLOT);
        long remaining = Math.max(0, target.fullPriceOriginal() - slotPaid);
        long price = Math.min(slot.price(), remaining);
        PlanSnapshot plan = subscriptionReader.getSubscriptionSnapshot(target.plannerId());
        long balanceBefore = walletLedgerService.balance(guestProfileId).total();

        Unlock unlock = unlockRepository.saveAndFlush(Unlock.slot(guestProfileId, proposalId, slotId,
                target.plannerId(), target.tripRequestId(), price, plan.plan(), plan.feeRateBps(), balanceBefore,
                key.value(), requestHash, LocalDateTime.now(clock)));
        if (price > 0) {
            SpendResult spent = walletLedgerService.spend(guestProfileId, LedgerKind.UNLOCK_SLOT, price,
                    unlock.getId());
            unlock.recordSpend(spent.ledgerEntryId(), spent.balanceAfter().total());
        }
        return new UnlockResultResponse(price, unlock.getBalanceAfter(), remaining - price,
                List.of(String.valueOf(slotId)));
    }

    private void requireUnlockable(long guestProfileId, long tripRequestId) {
        TripRequest request = tripRequestRepository.findById(tripRequestId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        if (!request.isOwnedBy(guestProfileId)) {
            throw new ApiException(SecurityErrorCode.FORBIDDEN);
        }
        boolean traveled = request.getStatus() == TripRequestStatus.TRAVELED
                || request.getStatus() == TripRequestStatus.ENDED
                || request.getEndDate().isBefore(LocalDate.now(clock));
        if (traveled) {
            throw new ApiException(UnlockErrorCode.REQUEST_NOT_OPEN_FOR_UNLOCK);
        }
    }

    private UnlockResultResponse replay(Unlock unlock, String requestHash) {
        if (!unlock.matchesRequest(requestHash)) {
            throw new ApiException(IdempotencyErrorCode.IDEMPOTENCY_KEY_REUSED);
        }
        if (unlock.getScope() == UnlockScope.SLOT) {
            ProposalSlotPrices prices = slotPriceReader.getSlotPrices(unlock.getProposalId());
            long slotPaid = unlockRepository.sumSlotPriceUpTo(unlock.getGuestProfileId(), unlock.getProposalId(),
                    unlock.getId());
            return new UnlockResultResponse(unlock.getPriceSnapshot(), unlock.getBalanceAfter(),
                    Math.max(0, prices.fullPrice() - slotPaid), List.of(String.valueOf(unlock.getProposalSlotId())));
        }
        return result(unlock, blindSlotReader.getBlindSlotIds(unlock.getProposalId()));
    }

    private static UnlockResultResponse result(Unlock unlock, List<Long> slotIds) {
        return new UnlockResultResponse(unlock.getPriceSnapshot(), unlock.getBalanceAfter(), 0,
                slotIds.stream().map(String::valueOf).toList());
    }

    private long guestProfileId(long accountId) {
        return guestProfileReader.findByAccountId(accountId)
                .map(GuestProfileSnapshot::guestProfileId)
                .orElseThrow(() -> new ApiException(GuestProfileErrorCode.SETUP_REQUIRED));
    }
}
