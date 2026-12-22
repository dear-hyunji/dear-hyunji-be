package com.dearhyunji.guest.proposal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.ErrorCode;
import com.dearhyunji.common.idempotency.IdempotencyErrorCode;
import com.dearhyunji.common.idempotency.IdempotencyKey;
import com.dearhyunji.common.security.SecurityErrorCode;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.proposal.domain.UnlockErrorCode;
import com.dearhyunji.guest.proposal.dto.UnlockResultResponse;
import com.dearhyunji.guest.proposal.service.UnlockService;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.common.pagination.InvalidCursorErrorCode;
import com.dearhyunji.guest.proposal.service.port.SettlementEntryType;
import com.dearhyunji.guest.proposal.service.port.SettlementSourceEntry;
import com.dearhyunji.guest.proposal.service.port.SettlementSourcePage;
import com.dearhyunji.guest.proposal.service.port.SettlementSourceReader;
import com.dearhyunji.guest.proposal.service.port.UnlockReader;
import com.dearhyunji.planner.subscription.domain.PlanType;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.domain.WalletErrorCode;
import com.dearhyunji.guest.wallet.dto.LedgerItemResponse;
import com.dearhyunji.guest.wallet.service.WalletQueryService;
import com.dearhyunji.guest.wallet.service.WalletLedgerService;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
class UnlockServiceTest {

    @Autowired
    UnlockService unlockService;

    @Autowired
    UnlockReader unlockReader;

    @Autowired
    SettlementSourceReader settlementSourceReader;

    @Autowired
    WalletLedgerService walletLedgerService;

    @Autowired
    WalletQueryService walletQueryService;

    @Autowired
    TripRequestCommandService tripRequestCommandService;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    LocalDate base;

    @BeforeEach
    void setUp() {
        base = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(20);
    }

    @Test
    void 전체_열기는_도장을_한_번_차감하고_요금제_수수료를_함께_저장한다() {
        Guest guest = guest("unlock-ok", 50);
        Proposal proposal = proposal(guest, 30, 10);
        long proposalId = proposal.id();

        UnlockResultResponse result = unlockService.unlockAll(guest.accountId, key("k-ok"), proposalId);

        assertThat(result.spent()).isEqualTo(30);
        assertThat(result.balanceAfter()).isEqualTo(20);
        assertThat(result.fullPriceNow()).isZero();
        assertThat(result.unlockedSlotIds()).containsExactlyElementsOf(proposal.slotIds().stream().map(String::valueOf).toList());
        assertThat(proposalStatus(proposalId)).isEqualTo("LOCKED");
        assertThat(walletLedgerService.balance(guest.profileId).total()).isEqualTo(20);
        assertThat(ledgerCount(guest.profileId, LedgerKind.UNLOCK_ALL)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForMap(
                "select plan_at_unlock, fee_rate_bps, price_snapshot from unlocks where guest_profile_id = ?",
                guest.profileId))
                .containsEntry("PLAN_AT_UNLOCK", "BASIC")
                .containsEntry("FEE_RATE_BPS", 5000);
        assertThat(unlockReader.getUnlockedSlots(guest.profileId, proposalId).allUnlocked()).isTrue();
        assertThat(unlockReader.getUnlockedSlots(guest.profileId, proposalId + 1).allUnlocked()).isFalse();
    }

    @Test
    void 같은_키로_다시_보내면_첫_결과를_돌려주고_다른_키면_409() {
        Guest guest = guest("unlock-replay", 50);
        Proposal proposal = proposal(guest, 30, 10);
        long proposalId = proposal.id();
        UnlockResultResponse first = unlockService.unlockAll(guest.accountId, key("k-replay"), proposalId);

        assertThat(unlockService.unlockAll(guest.accountId, key("k-replay"), proposalId)).isEqualTo(first);
        expectError(() -> unlockService.unlockAll(guest.accountId, key("k-replay"), proposalId + 1),
                IdempotencyErrorCode.IDEMPOTENCY_KEY_REUSED);
        expectError(() -> unlockService.unlockAll(guest.accountId, key("k-other"), proposalId),
                UnlockErrorCode.ALREADY_UNLOCKED);
        assertThat(ledgerCount(guest.profileId, LedgerKind.UNLOCK_ALL)).isEqualTo(1);
        assertThat(walletLedgerService.balance(guest.profileId).total()).isEqualTo(20);
    }

    @Test
    void 도장이_모자라면_402이고_열람_기록도_남지_않는다() {
        Guest guest = guest("unlock-poor", 10);
        Proposal proposal = proposal(guest, 30, 10);
        long proposalId = proposal.id();

        expectError(() -> unlockService.unlockAll(guest.accountId, key("k-poor"), proposalId),
                WalletErrorCode.INSUFFICIENT_STAMPS);
        assertThat(unlockCount(guest.profileId)).isZero();
        assertThat(proposalStatus(proposalId)).isEqualTo("SUBMITTED");
        assertThat(walletLedgerService.balance(guest.profileId).total()).isEqualTo(10);
    }

    @Test
    void 가격이_0이면_원장에_기록하지_않는다() {
        Guest guest = guest("unlock-free", 0);
        Proposal proposal = proposal(guest, 0, 0);
        long proposalId = proposal.id();

        UnlockResultResponse result = unlockService.unlockAll(guest.accountId, key("k-free"), proposalId);

        assertThat(result.spent()).isZero();
        assertThat(unlockCount(guest.profileId)).isEqualTo(1);
        assertThat(ledgerCount(guest.profileId, LedgerKind.UNLOCK_ALL)).isZero();
    }

    @Test
    void 남의_의뢰서_제안서는_403_여행이_끝났으면_409() {
        Guest owner = guest("unlock-owner", 50);
        Guest other = guest("unlock-other", 50);
        Proposal proposal = proposal(owner, 30, 10);
        long proposalId = proposal.id();

        expectError(() -> unlockService.unlockAll(other.accountId, key("k-other-guest"), proposalId),
                SecurityErrorCode.FORBIDDEN);
        assertThat(proposalStatus(proposalId)).isEqualTo("SUBMITTED");

        jdbcTemplate.update("update trip_requests set status = 'TRAVELED' where id = ?", owner.tripRequestId);
        expectError(() -> unlockService.unlockAll(owner.accountId, key("k-traveled"), proposalId),
                UnlockErrorCode.REQUEST_NOT_OPEN_FOR_UNLOCK);
        assertThat(unlockCount(owner.profileId) + unlockCount(other.profileId)).isZero();
    }

    @Test
    void 동시에_100번_열어도_차감은_한_번() throws Exception {
        Guest guest = guest("unlock-race", 100);
        Proposal proposal = proposal(guest, 30, 10);
        long proposalId = proposal.id();

        AtomicInteger success = new AtomicInteger();
        AtomicInteger already = new AtomicInteger();
        runConcurrently(100, i -> {
            try {
                unlockService.unlockAll(guest.accountId, key("k-race-" + i), proposalId);
                success.incrementAndGet();
            } catch (ApiException e) {
                if (e.errorCode() != UnlockErrorCode.ALREADY_UNLOCKED) {
                    throw e;
                }
                already.incrementAndGet();
            }
        });

        assertThat(success.get()).isEqualTo(1);
        assertThat(already.get()).isEqualTo(99);
        assertThat(walletLedgerService.balance(guest.profileId).total()).isEqualTo(70);
        assertThat(ledgerCount(guest.profileId, LedgerKind.UNLOCK_ALL)).isEqualTo(1);
        assertThat(unlockCount(guest.profileId)).isEqualTo(1);
    }

    @Test
    void 같은_키로_동시에_100번_보내도_차감은_한_번이고_모두_같은_결과() throws Exception {
        Guest guest = guest("unlock-race-key", 100);
        Proposal proposal = proposal(guest, 30, 10);
        long proposalId = proposal.id();

        List<UnlockResultResponse> results = java.util.Collections.synchronizedList(new ArrayList<>());
        runConcurrently(100, i -> results.add(unlockService.unlockAll(guest.accountId, key("k-same"), proposalId)));

        assertThat(results).hasSize(100).allMatch(result -> result.spent() == 30 && result.balanceAfter() == 70);
        assertThat(walletLedgerService.balance(guest.profileId).total()).isEqualTo(70);
        assertThat(ledgerCount(guest.profileId, LedgerKind.UNLOCK_ALL)).isEqualTo(1);
    }

    @Test
    void 없거나_제출_전인_제안서는_404() {
        Guest guest = guest("unlock-missing", 50);
        long draftId = proposal(guest, 30, 10).id();
        jdbcTemplate.update("delete from proposal_slots where proposal_id = ?", draftId);
        jdbcTemplate.update("update proposals set status = 'DRAFT', submitted_at = null, first_submitted_at = null "
                + "where id = ?", draftId);

        expectError(() -> unlockService.unlockAll(guest.accountId, key("k-missing"), Long.MAX_VALUE),
                CommonErrorCode.NOT_FOUND);
        expectError(() -> unlockService.unlockAll(guest.accountId, key("k-draft"), draftId),
                CommonErrorCode.NOT_FOUND);
        assertThat(walletLedgerService.balance(guest.profileId).total()).isEqualTo(50);
    }

    interface Work {
        void run(int index) throws Exception;
    }

    void runConcurrently(int count, Work work) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(32);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < count; i++) {
                int index = i;
                futures.add(executor.submit(() -> {
                    start.await();
                    work.run(index);
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get();
            }
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void 정산_원천은_보너스를_포함한_열람과_되돌림을_그날_원장_순서로_준다() {
        Guest guest = guest("settle-ok", 0);
        walletLedgerService.credit(guest.profileId, LedgerKind.CHARGE, 25, null);
        walletLedgerService.credit(guest.profileId, LedgerKind.BONUS, 10, null);
        Proposal proposal = proposal(guest, 30, 10);
        unlockService.unlockAll(guest.accountId, key("k-settle"), proposal.id());
        long plannerId = plannerOf(proposal.id());
        long unlockId = jdbcTemplate.queryForObject("select id from unlocks where proposal_id = ?", Long.class,
                proposal.id());
        long ledgerId = jdbcTemplate.queryForObject("select ledger_entry_id from unlocks where id = ?", Long.class,
                unlockId);
        long reversalId = walletLedgerService.reverse(guest.profileId, ledgerId);
        LocalDate today = LocalDate.now(TimeConfig.BUSINESS_ZONE);

        SettlementSourcePage first = settlementSourceReader.getSettlementSourceEntries(plannerId, today, null, 1);
        assertThat(first.items()).singleElement().satisfies(entry -> {
            assertThat(entry.sourceEntryId()).isEqualTo(ledgerId);
            assertThat(entry.unlockId()).isEqualTo(unlockId);
            assertThat(entry.entryType()).isEqualTo(SettlementEntryType.UNLOCK);
            assertThat(entry.bonusSpent()).isEqualTo(10);
            assertThat(entry.paidSpent()).isEqualTo(20);
            assertThat(entry.grossRevenueWon()).isEqualTo(3000);
            assertThat(entry.planAtUnlock()).isEqualTo(PlanType.BASIC);
            assertThat(entry.feeRateBps()).isEqualTo(5000);
            assertThat(entry.reversalOfSourceEntryId()).isNull();
        });
        assertThat(first.nextCursor()).isNotNull();

        SettlementSourcePage second = settlementSourceReader.getSettlementSourceEntries(plannerId, today,
                first.nextCursor(), 1);
        assertThat(second.items()).singleElement().satisfies(entry -> {
            assertThat(entry.sourceEntryId()).isEqualTo(reversalId);
            assertThat(entry.entryType()).isEqualTo(SettlementEntryType.REVERSAL);
            assertThat(entry.paidSpent()).isEqualTo(-20);
            assertThat(entry.bonusSpent()).isEqualTo(-10);
            assertThat(entry.grossRevenueWon()).isEqualTo(-3000);
            assertThat(entry.reversalOfSourceEntryId()).isEqualTo(ledgerId);
            assertThat(entry.feeRateBps()).isEqualTo(5000);
        });
        assertThat(second.nextCursor()).isNull();
        assertThat(first.items().getFirst().grossRevenueWon() + second.items().getFirst().grossRevenueWon()).isZero();
    }

    @Test
    void 정산_원천은_다른_날짜와_다른_플래너와_0도장_열람을_빼고_cursor는_조건에_묶인다() {
        Guest paid = guest("settle-scope", 50);
        Proposal proposal = proposal(paid, 30, 10);
        unlockService.unlockAll(paid.accountId, key("k-scope"), proposal.id());
        long plannerId = plannerOf(proposal.id());
        Guest free = guest("settle-free", 0);
        Proposal freeProposal = proposal(free, 0, 0);
        unlockService.unlockAll(free.accountId, key("k-free"), freeProposal.id());
        LocalDate today = LocalDate.now(TimeConfig.BUSINESS_ZONE);

        assertThat(settlementSourceReader.getSettlementSourceEntries(plannerId, today.minusDays(1), null, 10)
                .items()).isEmpty();
        assertThat(settlementSourceReader.getSettlementSourceEntries(plannerOf(freeProposal.id()), today, null, 10)
                .items()).isEmpty();
        List<SettlementSourceEntry> items = settlementSourceReader.getSettlementSourceEntries(plannerId, today, null,
                10).items();
        assertThat(items).extracting(SettlementSourceEntry::grossRevenueWon).containsExactly(3000L);

        Guest other = guest("settle-scope-2", 50);
        unlockService.unlockAll(other.accountId, key("k-scope-2"), proposal(other, 20, 10).id());
        String cursor = settlementSourceReader.getSettlementSourceEntries(plannerId, today, null, 1).nextCursor();
        assertThat(cursor).isNull();
        Guest more = guest("settle-scope-3", 50);
        long samePlannerProposal = proposalFor(more, plannerId, 20);
        unlockService.unlockAll(more.accountId, key("k-scope-3"), samePlannerProposal);
        cursor = settlementSourceReader.getSettlementSourceEntries(plannerId, today, null, 1).nextCursor();
        String issued = cursor;
        expectError(() -> settlementSourceReader.getSettlementSourceEntries(plannerId, today.plusDays(1), issued, 1),
                InvalidCursorErrorCode.INVALID_CURSOR);
        expectError(() -> settlementSourceReader.getSettlementSourceEntries(plannerId + 1, today, issued, 1),
                InvalidCursorErrorCode.INVALID_CURSOR);
        expectError(() -> settlementSourceReader.getSettlementSourceEntries(plannerId, today, null, 0),
                CommonErrorCode.BAD_REQUEST);
    }

    @Test
    void 열람_수는_제안서별로_연_여행자_수를_한_번에_세고_없으면_0이다() {
        Guest guest = guest("count-unlock", 50);
        Proposal opened = proposal(guest, 30, 10);
        Proposal untouched = proposal(guest("count-unlock-2", 0), 30, 10);
        unlockService.unlockAll(guest.accountId, key("k-count"), opened.id());

        assertThat(unlockReader.countUnlocks(List.of(opened.id(), untouched.id())))
                .containsEntry(opened.id(), 1L)
                .containsEntry(untouched.id(), 0L)
                .hasSize(2);
        assertThat(unlockReader.countUnlocks(List.of())).isEmpty();
    }

    @Test
    void 칸_열기는_칸_가격만큼_차감하고_전체_열기_가격을_그만큼_내린다() {
        Guest guest = guest("slot-ok", 50);
        Proposal proposal = proposal(guest, 25, 10);
        long first = proposal.slotIds().get(0);

        UnlockResultResponse result = unlockService.unlockSlot(guest.accountId, key("s-1"), proposal.id(), first);

        assertThat(result.spent()).isEqualTo(10);
        assertThat(result.balanceAfter()).isEqualTo(40);
        assertThat(result.fullPriceNow()).isEqualTo(15);
        assertThat(result.unlockedSlotIds()).containsExactly(String.valueOf(first));
        assertThat(proposalStatus(proposal.id())).isEqualTo("LOCKED");
        assertThat(ledgerCount(guest.profileId, LedgerKind.UNLOCK_SLOT)).isEqualTo(1);
        assertThat(unlockReader.getUnlockedSlots(guest.profileId, proposal.id()).isUnlocked(first)).isTrue();
        assertThat(unlockReader.getUnlockedSlots(guest.profileId, proposal.id())
                .isUnlocked(proposal.slotIds().get(1))).isFalse();

        UnlockResultResponse all = unlockService.unlockAll(guest.accountId, key("s-all"), proposal.id());
        assertThat(all.spent()).isEqualTo(15);
        assertThat(walletLedgerService.balance(guest.profileId).total()).isEqualTo(25);
    }

    @Test
    void 칸_가격_합이_전체_가격을_넘으면_남은_전체_가격까지만_받고_0이면_원장에_기록하지_않는다() {
        Guest guest = guest("slot-cap", 50);
        Proposal proposal = proposal(guest, 25, 10);
        List<Long> slots = proposal.slotIds();

        unlockService.unlockSlot(guest.accountId, key("c-1"), proposal.id(), slots.get(0));
        unlockService.unlockSlot(guest.accountId, key("c-2"), proposal.id(), slots.get(1));
        UnlockResultResponse third = unlockService.unlockSlot(guest.accountId, key("c-3"), proposal.id(),
                slots.get(2));

        assertThat(third.spent()).isEqualTo(5);
        assertThat(third.fullPriceNow()).isZero();
        assertThat(walletLedgerService.balance(guest.profileId).total()).isEqualTo(25);

        UnlockResultResponse all = unlockService.unlockAll(guest.accountId, key("c-all"), proposal.id());
        assertThat(all.spent()).isZero();
        assertThat(ledgerCount(guest.profileId, LedgerKind.UNLOCK_SLOT)).isEqualTo(3);
        assertThat(ledgerCount(guest.profileId, LedgerKind.UNLOCK_ALL)).isZero();
    }

    @Test
    void 칸_열기_같은_키는_첫_결과_이미_연_칸이나_전체_열기_뒤에는_409_남의_칸은_404() {
        Guest guest = guest("slot-replay", 50);
        Proposal proposal = proposal(guest, 25, 10);
        Proposal otherProposal = proposal(guest("slot-replay-2", 0), 25, 10);
        long first = proposal.slotIds().get(0);
        UnlockResultResponse firstResult = unlockService.unlockSlot(guest.accountId, key("r-1"), proposal.id(), first);
        unlockService.unlockSlot(guest.accountId, key("r-2"), proposal.id(), proposal.slotIds().get(1));

        assertThat(unlockService.unlockSlot(guest.accountId, key("r-1"), proposal.id(), first))
                .isEqualTo(firstResult);
        expectError(() -> unlockService.unlockSlot(guest.accountId, key("r-1"), proposal.id(),
                proposal.slotIds().get(2)), IdempotencyErrorCode.IDEMPOTENCY_KEY_REUSED);
        expectError(() -> unlockService.unlockSlot(guest.accountId, key("r-again"), proposal.id(), first),
                UnlockErrorCode.ALREADY_UNLOCKED);
        expectError(() -> unlockService.unlockSlot(guest.accountId, key("r-other"), proposal.id(),
                otherProposal.slotIds().get(0)), CommonErrorCode.NOT_FOUND);

        unlockService.unlockAll(guest.accountId, key("r-all"), proposal.id());
        expectError(() -> unlockService.unlockSlot(guest.accountId, key("r-after-all"), proposal.id(),
                proposal.slotIds().get(2)), UnlockErrorCode.ALREADY_UNLOCKED);
        assertThat(ledgerCount(guest.profileId, LedgerKind.UNLOCK_SLOT)).isEqualTo(2);
    }

    @Test
    void 가리지_않은_칸은_404이고_남의_의뢰서는_403() {
        Guest owner = guest("slot-owner", 50);
        Guest other = guest("slot-other", 50);
        Proposal proposal = proposal(owner, 25, 10);
        long open = proposal.slotIds().get(0);
        jdbcTemplate.update("update proposal_slots set blind = false, price = 0 where id = ?", open);

        expectError(() -> unlockService.unlockSlot(owner.accountId, key("o-open"), proposal.id(), open),
                CommonErrorCode.NOT_FOUND);
        expectError(() -> unlockService.unlockSlot(other.accountId, key("o-other"), proposal.id(),
                proposal.slotIds().get(1)), SecurityErrorCode.FORBIDDEN);
        assertThat(unlockCount(owner.profileId) + unlockCount(other.profileId)).isZero();
    }

    @Test
    void 같은_칸을_다른_키로_동시에_100번_열어도_차감은_한_번() throws Exception {
        Guest guest = guest("slot-race", 50);
        Proposal proposal = proposal(guest, 25, 10);
        long slot = proposal.slotIds().get(0);
        AtomicInteger ok = new AtomicInteger();

        runConcurrently(100, index -> {
            try {
                unlockService.unlockSlot(guest.accountId, key("race-" + index), proposal.id(), slot);
                ok.incrementAndGet();
            } catch (ApiException e) {
                assertThat(e.errorCode()).isEqualTo(UnlockErrorCode.ALREADY_UNLOCKED);
            }
        });

        assertThat(ok).hasValue(1);
        assertThat(walletLedgerService.balance(guest.profileId).total()).isEqualTo(40);
        assertThat(ledgerCount(guest.profileId, LedgerKind.UNLOCK_SLOT)).isEqualTo(1);
    }

    @Test
    void 도장_내역의_열람과_되돌림에_어느_의뢰서_제안서인지_준다() {
        Guest guest = guest("ledger-link", 50);
        Proposal proposal = proposal(guest, 25, 10);
        unlockService.unlockSlot(guest.accountId, key("l-slot"), proposal.id(), proposal.slotIds().get(0));
        long slotEntry = jdbcTemplate.queryForObject("select ledger_entry_id from unlocks where id = ("
                        + "select max(id) from unlocks where guest_profile_id = ?)", Long.class, guest.profileId);
        walletLedgerService.reverse(guest.profileId, slotEntry);

        List<LedgerItemResponse> items = walletQueryService.ledger(guest.accountId, null, null).items();

        String trip = base.format(DateTimeFormatter.ofPattern("M/d")) + "~"
                + base.plusDays(1).format(DateTimeFormatter.ofPattern("M/d")) + " 여행";
        assertThat(items).extracting(LedgerItemResponse::kind)
                .containsExactly(LedgerKind.REVERSAL, LedgerKind.UNLOCK_SLOT, LedgerKind.CHARGE);
        assertThat(items.get(0).detail()).isEqualTo("칸 열기 취소 · " + trip);
        assertThat(items.get(1).detail()).isEqualTo(trip);
        assertThat(items.subList(0, 2)).allSatisfy(item -> {
            assertThat(item.proposalId()).isEqualTo(String.valueOf(proposal.id()));
            assertThat(item.tripRequestId()).isEqualTo(String.valueOf(guest.tripRequestId));
        });
        assertThat(items.get(2).proposalId()).isNull();
        assertThat(items.get(2).tripRequestId()).isNull();
    }

    record Guest(long accountId, long profileId, long tripRequestId) {
    }

    Guest guest(String providerId, long stamps) {
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, providerId);
        long profileId = guestFixture.guestProfile(providerId);
        if (stamps > 0) {
            walletLedgerService.credit(profileId, LedgerKind.CHARGE, stamps, null);
        }
        long tripRequestId = tripRequestCommandService.create(accountId, new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(guestFixture.travelZoneId()), base, base.plusDays(1))),
                1, 0, List.of("먹거리"), 0, List.of(), "", List.of(), null));
        return new Guest(accountId, profileId, tripRequestId);
    }

    record Proposal(long id, List<Long> slotIds) {
    }

    Proposal proposal(Guest guest, int fullPrice, int slotPrice) {
        return proposal(guest, planner("planner-of-" + guest.profileId), fullPrice, slotPrice);
    }

    long proposalFor(Guest guest, long plannerId, int fullPrice) {
        return proposal(guest, plannerId, fullPrice, 10).id();
    }

    long plannerOf(long proposalId) {
        return jdbcTemplate.queryForObject("select planner_id from proposals where id = ?", Long.class, proposalId);
    }

    Proposal proposal(Guest guest, long plannerId, int fullPrice, int slotPrice) {
        long rowId = jdbcTemplate.queryForObject(
                "select min(id) from trip_request_regions where trip_request_id = ?", Long.class, guest.tripRequestId);
        LocalDateTime now = LocalDateTime.now(TimeConfig.BUSINESS_ZONE);
        jdbcTemplate.update("insert into proposals (planner_id, trip_request_id, trip_request_region_id, region_id, "
                        + "status, full_price, draft_content, first_submitted_at, submitted_at, created_at, updated_at) "
                        + "values (?, ?, ?, ?, 'SUBMITTED', ?, '{}', ?, ?, ?, ?)",
                plannerId, guest.tripRequestId, rowId, guestFixture.travelZoneId(), fullPrice, now, now, now, now);
        long proposalId = jdbcTemplate.queryForObject(
                "select id from proposals where trip_request_region_id = ? and planner_id = ?", Long.class,
                rowId, plannerId);
        for (int order = 1; order <= 3; order++) {
            jdbcTemplate.update("insert into proposal_slots (proposal_id, day_no, visit_date, sort_order, source, "
                            + "kakao_place_id, name, category, address_name, longitude, latitude, place_url, "
                            + "closed_days_source, visit_time, note, blind, owner_recommended, price, hint, response, "
                            + "created_at) values (?, 1, ?, ?, 'KAKAO_DIRECT', ?, '장소', 'CAFE', '주소', 126.9, 37.5, "
                            + "'https://place.map.kakao.com/1', 'UNCONFIRMED', '10:00', '', true, false, ?, '', '', ?)",
                    proposalId, base, order, "kakao-" + order, slotPrice, now);
        }
        List<Long> slotIds = jdbcTemplate.queryForList(
                "select id from proposal_slots where proposal_id = ? order by sort_order", Long.class, proposalId);
        return new Proposal(proposalId, slotIds);
    }

    String proposalStatus(long proposalId) {
        return jdbcTemplate.queryForObject("select status from proposals where id = ?", String.class, proposalId);
    }

    long planner(String providerId) {
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.NAVER, providerId);
        LocalDateTime now = LocalDateTime.now(TimeConfig.BUSINESS_ZONE);
        jdbcTemplate.update("insert into planner_profiles "
                        + "(account_id, region_id, onboarded_at, region_changed_at, created_at, updated_at) "
                        + "values (?, ?, ?, ?, ?, ?)",
                accountId, guestFixture.travelZoneId(), now, now, now, now);
        return jdbcTemplate.queryForObject("select id from planner_profiles where account_id = ?", Long.class,
                accountId);
    }

    long ledgerCount(long guestProfileId, LedgerKind kind) {
        return jdbcTemplate.queryForObject("select count(*) from wallet_ledger_entries e "
                + "join wallets w on w.id = e.wallet_id where w.guest_profile_id = ? and e.kind = ?",
                Long.class, guestProfileId, kind.name());
    }

    long unlockCount(long guestProfileId) {
        return jdbcTemplate.queryForObject("select count(*) from unlocks where guest_profile_id = ?", Long.class,
                guestProfileId);
    }

    static IdempotencyKey key(String value) {
        return IdempotencyKey.from(value);
    }

    static void expectError(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run)
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
