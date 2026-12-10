package com.dearhyunji.planner.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.common.idempotency.IdempotencyKey;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.proposal.service.UnlockService;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.service.WalletLedgerService;
import com.dearhyunji.planner.settlement.domain.SettlementRun;
import com.dearhyunji.planner.settlement.dto.SettlementResponse;
import com.dearhyunji.planner.settlement.repository.SettlementRunRepository;
import com.dearhyunji.planner.settlement.service.SettlementBatch;
import com.dearhyunji.planner.settlement.service.SettlementQueryService;
import com.dearhyunji.support.GuestFixture;

/**
 * 실제 열람·되돌림 → 석래 님 정산 원천 Port → 정산 배치 → 월별 조회까지 한 번에 본다.
 * 원장 합계와 정산 합계의 차이가 0원인지(대사)도 여기서 확인한다.
 */
@ActiveProfiles("test")
@SpringBootTest
class SettlementIntegrationTest {

    @Autowired
    SettlementBatch batch;

    @Autowired
    SettlementQueryService queryService;

    @Autowired
    SettlementRunRepository runRepository;

    @Autowired
    UnlockService unlockService;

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

    LocalDate today;
    LocalDate tripStart;

    @BeforeEach
    void setUp() {
        today = LocalDate.now(TimeConfig.BUSINESS_ZONE);
        tripStart = today.plusDays(20);
    }

    @Test
    void 끝난_날의_열람과_되돌림을_한_번만_정산하고_날짜_요금제별로_묶어_보여준다() {
        long plannerId = planner();
        Guest kept = guest(50);
        Guest reversed = guest(50);
        long keptProposal = proposal(kept, plannerId, 30);
        long reversedProposal = proposal(reversed, plannerId, 20);
        unlockService.unlockAll(kept.accountId, key(), keptProposal);
        unlockService.unlockAll(reversed.accountId, key(), reversedProposal);
        long reversedLedger = jdbcTemplate.queryForObject(
                "select ledger_entry_id from unlocks where proposal_id = ?", Long.class, reversedProposal);
        walletLedgerService.reverse(reversed.profileId, reversedLedger);

        // 오늘은 아직 끝나지 않은 날이라 정산하지 않는다.
        batch.run(today, LocalDateTime.now(TimeConfig.BUSINESS_ZONE));
        assertThat(entryCount(plannerId)).isZero();

        // 내일 배치가 오늘 원천(열람 2건 + 되돌림 1건)을 정산한다. 다시 돌려도 늘지 않는다.
        batch.run(today.plusDays(1), LocalDateTime.now(TimeConfig.BUSINESS_ZONE));
        assertThat(entryCount(plannerId)).isEqualTo(3);
        batch.run(today.plusDays(2), LocalDateTime.now(TimeConfig.BUSINESS_ZONE));
        assertThat(entryCount(plannerId)).isEqualTo(3);

        SettlementResponse response = queryService.monthly(plannerId, null);

        // 30도장 열람만 남는다: 매출 3,000원, BASIC 50% 수수료 1,500원, 지급 1,500원.
        assertThat(response.month()).isEqualTo(today.toString().substring(0, 7));
        assertThat(response.months()).containsExactly(response.month());
        assertThat(response.rows()).singleElement().satisfies(row -> {
            assertThat(row.date()).isEqualTo(today.toString());
            assertThat(row.unlocks()).isEqualTo(1);
            assertThat(row.revenueWon()).isEqualTo(3000);
            assertThat(row.feeRatePercent()).isEqualTo(50);
            assertThat(row.planAtUnlock()).isEqualTo("BASIC");
            assertThat(row.feeWon()).isEqualTo(1500);
            assertThat(row.payoutWon()).isEqualTo(1500);
            assertThat(row.paid()).isFalse();
        });
        assertThat(response.revenueWon()).isEqualTo(3000);
        assertThat(response.payoutWon()).isEqualTo(1500);

        // 대사: 이 플래너 열람의 원장 합계(차감 −, 되돌림 +)를 원으로 바꾼 값과 정산 매출 합계가 같다.
        long ledgerWon = jdbcTemplate.queryForObject("""
                select coalesce(sum(-(e.paid_delta + e.bonus_delta)), 0) * 100
                from wallet_ledger_entries e
                join unlocks u on e.id = u.ledger_entry_id or e.reversal_of_id = u.ledger_entry_id
                where u.planner_id = ?
                """, Long.class, plannerId);
        long settledWon = jdbcTemplate.queryForObject(
                "select coalesce(sum(gross_revenue_won), 0) from settlement_entries where planner_id = ?",
                Long.class, plannerId);
        assertThat(ledgerWon - settledWon).isZero();
    }

    @Test
    void 배치가_며칠_멈췄어도_완료_기록이_없는_날부터_따라잡는다() {
        long plannerId = planner();
        Guest guest = guest(50);
        unlockService.unlockAll(guest.accountId, key(), proposal(guest, plannerId, 30));
        // 오늘 이전은 모두 완료, 오늘부터는 기록 없음 = 오늘 이후 배치가 한 번도 돌지 않은 상태
        jdbcTemplate.update("delete from settlement_runs where settlement_date >= ?", today);
        LocalDate todayAfterOutage = today.plusDays(6);
        for (LocalDate date = todayAfterOutage.minusDays(31); date.isBefore(today); date = date.plusDays(1)) {
            if (!runRepository.existsById(date)) {
                runRepository.save(SettlementRun.completed(date, LocalDateTime.now(TimeConfig.BUSINESS_ZONE)));
            }
        }

        // 6일 뒤 배치: 최근 3일만 보면 오늘은 빠지지만, 완료 기록이 없는 오늘부터 따라잡는다.
        batch.run(todayAfterOutage, LocalDateTime.now(TimeConfig.BUSINESS_ZONE));

        assertThat(entryCount(plannerId)).isOne();
        assertThat(runRepository.findCompletedDates(today, todayAfterOutage.minusDays(1))).hasSize(6);
    }

    @Test
    void 내역이_없으면_이번_달_빈_정산이고_month_형식이_틀리면_400() {
        long plannerId = planner();

        SettlementResponse empty = queryService.monthly(plannerId, "2026-01");
        assertThat(empty.month()).isEqualTo("2026-01");
        assertThat(empty.rows()).isEmpty();
        assertThat(empty.revenueWon()).isZero();
        assertThat(empty.months()).containsExactly(today.toString().substring(0, 7));

        assertThatThrownBy(() -> queryService.monthly(plannerId, "2026-13"))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(CommonErrorCode.BAD_REQUEST));
    }

    record Guest(long accountId, long profileId, long tripRequestId) {
    }

    Guest guest(long stamps) {
        String providerId = "settlement-guest-" + UUID.randomUUID();
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, providerId);
        long profileId = guestFixture.guestProfile(providerId);
        walletLedgerService.credit(profileId, LedgerKind.CHARGE, stamps, null);
        long tripRequestId = tripRequestCommandService.create(accountId, new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(guestFixture.travelZoneId()), tripStart, tripStart.plusDays(1))),
                1, 0, List.of("먹거리"), 0, List.of(), "", List.of(), null));
        return new Guest(accountId, profileId, tripRequestId);
    }

    long planner() {
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.NAVER, "settlement-planner-" + UUID.randomUUID());
        LocalDateTime now = LocalDateTime.now(TimeConfig.BUSINESS_ZONE);
        jdbcTemplate.update("insert into planner_profiles "
                        + "(account_id, region_id, onboarded_at, region_changed_at, created_at, updated_at) "
                        + "values (?, ?, ?, ?, ?, ?)",
                accountId, guestFixture.travelZoneId(), now, now, now, now);
        return jdbcTemplate.queryForObject("select id from planner_profiles where account_id = ?", Long.class,
                accountId);
    }

    /** 제출된 제안서와 가린 칸 하나를 바로 넣는다. 전체 열기 가격 = fullPrice 도장. */
    long proposal(Guest guest, long plannerId, int fullPrice) {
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
        jdbcTemplate.update("insert into proposal_slots (proposal_id, day_no, visit_date, sort_order, source, "
                        + "kakao_place_id, name, category, address_name, longitude, latitude, place_url, "
                        + "closed_days_source, visit_time, note, blind, owner_recommended, price, hint, response, "
                        + "created_at) values (?, 1, ?, 1, 'KAKAO_DIRECT', 'kakao-s', '장소', 'CAFE', '주소', 126.9, 37.5, "
                        + "'https://place.map.kakao.com/1', 'UNCONFIRMED', '10:00', '', true, false, ?, '', '', ?)",
                proposalId, tripStart, Math.min(fullPrice, 10), now);
        return proposalId;
    }

    long entryCount(long plannerId) {
        return jdbcTemplate.queryForObject("select count(*) from settlement_entries where planner_id = ?", Long.class,
                plannerId);
    }

    static IdempotencyKey key() {
        return IdempotencyKey.from("settle-" + UUID.randomUUID());
    }
}
