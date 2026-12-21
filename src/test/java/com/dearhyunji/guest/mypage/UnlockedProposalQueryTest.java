package com.dearhyunji.guest.mypage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.idempotency.IdempotencyKey;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.mypage.dto.UnlockedProposalResponse;
import com.dearhyunji.guest.mypage.service.UnlockedProposalQueryService;
import com.dearhyunji.guest.profile.domain.GuestProfileErrorCode;
import com.dearhyunji.guest.proposal.service.UnlockService;
import com.dearhyunji.guest.review.dto.ReviewRequest;
import com.dearhyunji.guest.review.service.ReviewService;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.service.WalletLedgerService;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
class UnlockedProposalQueryTest {

    @Autowired
    UnlockedProposalQueryService queryService;

    @Autowired
    UnlockService unlockService;

    @Autowired
    ReviewService reviewService;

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

    final LocalDate today = LocalDate.now(TimeConfig.BUSINESS_ZONE);

    @Test
    void 연_제안서를_마지막으로_연_순서로_보여주고_후기를_쓰면_reviewed가_된다() {
        Guest guest = guest("unlocked-list");
        long planner = planner("unlocked-list-planner");
        long other = planner("unlocked-list-planner-2");
        long tripA = trip(guest);
        long tripB = trip(guest);
        long first = unlocked(guest, tripA, planner, "k-unlocked-1");
        long second = unlocked(guest, tripB, other, "k-unlocked-2");
        endTrip(tripA, today.minusDays(1));

        List<UnlockedProposalResponse> rows = queryService.list(guest.accountId);

        String zone = zoneName();
        LocalDate start = today.minusDays(2);
        LocalDate end = today.minusDays(1);
        assertThat(rows).extracting(UnlockedProposalResponse::proposalId)
                .containsExactly(String.valueOf(second), String.valueOf(first));
        UnlockedProposalResponse ended = rows.get(1);
        assertThat(ended.title()).isEqualTo(zone + " 1박 2일 · " + md(start) + " ~ " + md(end));
        assertThat(ended.summary()).isEqualTo("여성 1명 · 먹거리 · " + zone + " 현지 제안\n장소 0곳 · " + md(today)
                + " 전체 열기");
        assertThat(ended.unlockedLabel()).isEqualTo("전체 열기");
        assertThat(ended.reviewable()).isTrue();
        assertThat(ended.reviewed()).isFalse();
        assertThat(rows.getFirst().reviewable()).isFalse();

        reviewService.write(guest.accountId, first, new ReviewRequest(90, ""));
        UnlockedProposalResponse after = queryService.list(guest.accountId).get(1);
        assertThat(after.reviewable()).isFalse();
        assertThat(after.reviewed()).isTrue();
    }

    @Test
    void 도장_0개로_연_제안서는_후기를_쓸_수_없다() {
        Guest guest = guest("unlocked-free");
        long trip = trip(guest);
        long proposalId = proposal(trip, planner("unlocked-free-planner"));
        insertFreeUnlock(guest, trip, proposalId);
        endTrip(trip, today.minusDays(1));

        UnlockedProposalResponse row = queryService.list(guest.accountId).getFirst();

        assertThat(row.proposalId()).isEqualTo(String.valueOf(proposalId));
        assertThat(row.tripRequestId()).isEqualTo(String.valueOf(trip));
        assertThat(row.reviewable()).isFalse();
    }

    @Test
    void 연_적이_없으면_빈_목록이고_설정_전이면_409() {
        assertThat(queryService.list(guest("unlocked-none").accountId)).isEmpty();

        long beforeSetup = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, "unlocked-before-setup");
        assertThatThrownBy(() -> queryService.list(beforeSetup))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode())
                        .isEqualTo(GuestProfileErrorCode.SETUP_REQUIRED));
    }

    record Guest(long accountId, long profileId) {
    }

    Guest guest(String providerId) {
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, providerId);
        long profileId = guestFixture.guestProfile(providerId);
        walletLedgerService.credit(profileId, LedgerKind.CHARGE, 100, null);
        return new Guest(accountId, profileId);
    }

    long trip(Guest guest) {
        LocalDate start = today.plusDays(20);
        return tripRequestCommandService.create(guest.accountId, new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(guestFixture.travelZoneId()), start, start.plusDays(1))),
                1, 0, List.of("먹거리"), 0, List.of(), "", List.of(), null));
    }

    long unlocked(Guest guest, long trip, long planner, String key) {
        long proposalId = proposal(trip, planner);
        unlockService.unlockAll(guest.accountId, IdempotencyKey.from(key), proposalId);
        return proposalId;
    }

    long proposal(long trip, long planner) {
        long rowId = jdbcTemplate.queryForObject(
                "select min(id) from trip_request_regions where trip_request_id = ?", Long.class, trip);
        LocalDateTime now = LocalDateTime.now(TimeConfig.BUSINESS_ZONE);
        jdbcTemplate.update("insert into proposals (planner_id, trip_request_id, trip_request_region_id, region_id, "
                        + "status, full_price, draft_content, first_submitted_at, submitted_at, created_at, updated_at) "
                        + "values (?, ?, ?, ?, 'SUBMITTED', 30, '{}', ?, ?, ?, ?)",
                planner, trip, rowId, guestFixture.travelZoneId(), now, now, now, now);
        return jdbcTemplate.queryForObject(
                "select id from proposals where trip_request_region_id = ? and planner_id = ?", Long.class,
                rowId, planner);
    }

    void insertFreeUnlock(Guest guest, long trip, long proposalId) {
        long planner = jdbcTemplate.queryForObject("select planner_id from proposals where id = ?", Long.class,
                proposalId);
        jdbcTemplate.update("insert into unlocks (guest_profile_id, proposal_id, full_proposal_id, scope, planner_id, "
                        + "trip_request_id, price_snapshot, plan_at_unlock, fee_rate_bps, balance_after, "
                        + "idempotency_key, request_hash, created_at) "
                        + "values (?, ?, ?, 'ALL', ?, ?, 0, 'BASIC', 5000, 0, ?, 'h', ?)",
                guest.profileId, proposalId, proposalId, planner, trip, "free-" + proposalId,
                LocalDateTime.now(TimeConfig.BUSINESS_ZONE));
    }

    void endTrip(long trip, LocalDate end) {
        LocalDate start = end.minusDays(1);
        jdbcTemplate.update("update trip_request_regions set start_date = ?, end_date = ? where trip_request_id = ?",
                start, end, trip);
        jdbcTemplate.update("update trip_requests set start_date = ?, end_date = ?, status = 'TRAVELED' where id = ?",
                start, end, trip);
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

    String zoneName() {
        return jdbcTemplate.queryForObject("select name from regions where id = ?", String.class,
                guestFixture.travelZoneId());
    }

    static String md(LocalDate date) {
        return date.getMonthValue() + "." + String.format("%02d", date.getDayOfMonth());
    }
}
