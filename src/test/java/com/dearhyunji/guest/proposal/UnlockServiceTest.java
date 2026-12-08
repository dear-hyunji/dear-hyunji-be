package com.dearhyunji.guest.proposal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;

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
import com.dearhyunji.guest.proposal.service.port.ProposalUnlockPort;
import com.dearhyunji.guest.proposal.service.port.UnlockReader;
import com.dearhyunji.guest.proposal.service.port.UnlockTarget;
import com.dearhyunji.guest.proposal.service.port.UnlockTarget.BlindSlot;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.domain.WalletErrorCode;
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
    WalletLedgerService walletLedgerService;

    @Autowired
    TripRequestCommandService tripRequestCommandService;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @MockitoBean
    ProposalUnlockPort proposalPort;

    LocalDate base;

    @BeforeEach
    void setUp() {
        base = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(20);
    }

    @Test
    void 전체_열기는_도장을_한_번_차감하고_요금제_수수료를_함께_저장한다() {
        Guest guest = guest("unlock-ok", 50);
        long proposalId = proposal(guest, 30, List.of(new BlindSlot(11, 20), new BlindSlot(12, 20)));

        UnlockResultResponse result = unlockService.unlockAll(guest.accountId, key("k-ok"), proposalId);

        assertThat(result.spent()).isEqualTo(30);
        assertThat(result.balanceAfter()).isEqualTo(20);
        assertThat(result.fullPriceNow()).isZero();
        assertThat(result.unlockedSlotIds()).containsExactly("11", "12");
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
        long proposalId = proposal(guest, 30, List.of(new BlindSlot(21, 20), new BlindSlot(22, 20)));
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
        long proposalId = proposal(guest, 30, List.of(new BlindSlot(31, 20), new BlindSlot(32, 20)));

        expectError(() -> unlockService.unlockAll(guest.accountId, key("k-poor"), proposalId),
                WalletErrorCode.INSUFFICIENT_STAMPS);
        assertThat(unlockCount(guest.profileId)).isZero();
        assertThat(walletLedgerService.balance(guest.profileId).total()).isEqualTo(10);
    }

    @Test
    void 가격이_0이면_원장에_기록하지_않는다() {
        Guest guest = guest("unlock-free", 0);
        long proposalId = proposal(guest, 0, List.of(new BlindSlot(41, 0), new BlindSlot(42, 0)));

        UnlockResultResponse result = unlockService.unlockAll(guest.accountId, key("k-free"), proposalId);

        assertThat(result.spent()).isZero();
        assertThat(unlockCount(guest.profileId)).isEqualTo(1);
        assertThat(ledgerCount(guest.profileId, LedgerKind.UNLOCK_ALL)).isZero();
    }

    @Test
    void 남의_의뢰서_제안서는_403_여행이_끝났으면_409() {
        Guest owner = guest("unlock-owner", 50);
        Guest other = guest("unlock-other", 50);
        long proposalId = proposal(owner, 30, List.of(new BlindSlot(51, 20), new BlindSlot(52, 20)));

        expectError(() -> unlockService.unlockAll(other.accountId, key("k-other-guest"), proposalId),
                SecurityErrorCode.FORBIDDEN);

        jdbcTemplate.update("update trip_requests set status = 'TRAVELED' where id = ?", owner.tripRequestId);
        expectError(() -> unlockService.unlockAll(owner.accountId, key("k-traveled"), proposalId),
                UnlockErrorCode.REQUEST_NOT_OPEN_FOR_UNLOCK);
        assertThat(unlockCount(owner.profileId) + unlockCount(other.profileId)).isZero();
    }

    @Test
    void 동시에_100번_열어도_차감은_한_번() throws Exception {
        Guest guest = guest("unlock-race", 100);
        long proposalId = proposal(guest, 30, List.of(new BlindSlot(61, 20), new BlindSlot(62, 20)));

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
        long proposalId = proposal(guest, 30, List.of(new BlindSlot(71, 20), new BlindSlot(72, 20)));

        List<UnlockResultResponse> results = java.util.Collections.synchronizedList(new ArrayList<>());
        runConcurrently(100, i -> results.add(unlockService.unlockAll(guest.accountId, key("k-same"), proposalId)));

        assertThat(results).hasSize(100).allMatch(result -> result.spent() == 30 && result.balanceAfter() == 70);
        assertThat(walletLedgerService.balance(guest.profileId).total()).isEqualTo(70);
        assertThat(ledgerCount(guest.profileId, LedgerKind.UNLOCK_ALL)).isEqualTo(1);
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

    long proposal(Guest guest, long fullPrice, List<BlindSlot> slots) {
        long proposalId = guest.tripRequestId * 1000;
        long plannerId = planner("planner-of-" + guest.profileId);
        UnlockTarget target = new UnlockTarget(proposalId, guest.tripRequestId, plannerId, fullPrice, slots);
        given(proposalPort.lockForUnlock(proposalId)).willReturn(target);
        given(proposalPort.findUnlockTarget(proposalId)).willReturn(Optional.of(target));
        given(proposalPort.lockForUnlock(proposalId + 1)).willReturn(
                new UnlockTarget(proposalId + 1, guest.tripRequestId, plannerId, fullPrice, slots));
        return proposalId;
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
