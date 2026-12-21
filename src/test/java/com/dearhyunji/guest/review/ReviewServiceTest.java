package com.dearhyunji.guest.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.ErrorCode;
import com.dearhyunji.common.idempotency.IdempotencyKey;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.proposal.service.UnlockService;
import com.dearhyunji.guest.review.domain.ReviewErrorCode;
import com.dearhyunji.guest.review.dto.ReviewRequest;
import com.dearhyunji.guest.review.dto.ReviewTargetResponse;
import com.dearhyunji.guest.review.service.ReviewService;
import com.dearhyunji.guest.review.service.port.LatestReviewReader;
import com.dearhyunji.guest.review.service.port.LocalScore;
import com.dearhyunji.guest.review.service.port.LocalScoreReader;
import com.dearhyunji.guest.review.service.port.ReviewQuote;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.service.WalletLedgerService;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
class ReviewServiceTest {

    @Autowired
    ReviewService reviewService;

    @Autowired
    LocalScoreReader localScoreReader;

    @Autowired
    LatestReviewReader latestReviewReader;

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

    final LocalDate today = LocalDate.now(TimeConfig.BUSINESS_ZONE);

    @Test
    void 도장을_써서_연_제안서는_여행이_끝난_다음_날_후기를_쓴다() {
        Guest guest = guest("review-ok");
        long trip = trip(guest);
        long planner = planner("review-ok-planner");
        long proposalId = unlocked(guest, trip, planner, "k-ok");
        endTrip(trip, today.minusDays(1));

        ReviewTargetResponse target = reviewService.reviewTarget(guest.accountId, proposalId);
        reviewService.write(guest.accountId, proposalId, new ReviewRequest(85, "  현지 맛집이 최고였어요  "));

        assertThat(target.proposalId()).isEqualTo(String.valueOf(proposalId));
        assertThat(target.title()).endsWith(" · " + today.minusDays(2) + " ~ " + today.minusDays(1));
        assertThat(target.deadline()).isEqualTo(today.plusDays(13));
        assertThat(jdbcTemplate.queryForMap("select score, text, planner_id, trip_request_id, score_month "
                + "from reviews where proposal_id = ?", proposalId))
                .containsEntry("SCORE", 85)
                .containsEntry("TEXT", "현지 맛집이 최고였어요")
                .containsEntry("PLANNER_ID", planner)
                .containsEntry("TRIP_REQUEST_ID", trip)
                .containsEntry("SCORE_MONTH", java.sql.Date.valueOf(today.withDayOfMonth(1)));
    }

    @Test
    void 여행이_끝나기_전이나_14일이_지나면_409() {
        Guest guest = guest("review-window");
        long trip = trip(guest);
        long proposalId = unlocked(guest, trip, planner("review-window-planner"), "k-window");

        endTrip(trip, today);
        String opens = today.plusDays(1).getMonthValue() + "월 " + today.plusDays(1).getDayOfMonth() + "일부터 후기를 쓸 수 있어요.";
        expectNotOpen(() -> reviewService.reviewTarget(guest.accountId, proposalId), opens);
        expectNotOpen(() -> write(guest, proposalId, 80), opens);

        endTrip(trip, today.minusDays(15));
        expectError(() -> write(guest, proposalId, 80), ReviewErrorCode.REVIEW_CLOSED);

        endTrip(trip, today.minusDays(14));
        jdbcTemplate.update("update trip_requests set status = 'ENDED' where id = ?", trip);
        expectError(() -> write(guest, proposalId, 80), ReviewErrorCode.REVIEW_CLOSED);

        jdbcTemplate.update("update trip_requests set status = 'TRAVELED' where id = ?", trip);
        write(guest, proposalId, 80);
        assertThat(reviewCount(proposalId)).isEqualTo(1);
    }

    @Test
    void 안_열었거나_0도장으로_열었거나_되돌린_열람이면_403() {
        Guest guest = guest("review-unpaid");
        Guest other = guest("review-unpaid-other");
        long trip = trip(guest);
        long paid = unlocked(guest, trip, planner("review-unpaid-p1"), "k-paid");
        long free = proposal(trip, planner("review-unpaid-p2"));
        long reversed = unlocked(guest, trip, planner("review-unpaid-p3"), "k-reversed");
        insertFreeUnlock(guest, trip, free);
        long ledgerEntryId = jdbcTemplate.queryForObject(
                "select ledger_entry_id from unlocks where proposal_id = ?", Long.class, reversed);
        walletLedgerService.reverse(guest.profileId, ledgerEntryId);
        endTrip(trip, today.minusDays(1));

        expectError(() -> write(other, paid, 80), ReviewErrorCode.NOT_UNLOCKED);
        expectError(() -> write(guest, free, 80), ReviewErrorCode.NOT_UNLOCKED);
        expectError(() -> write(guest, reversed, 80), ReviewErrorCode.NOT_UNLOCKED);
        expectError(() -> reviewService.reviewTarget(guest.accountId, free), ReviewErrorCode.NOT_UNLOCKED);
        expectError(() -> write(guest, paid + 1000, 80), ReviewErrorCode.NOT_UNLOCKED);
    }

    @Test
    void 점수는_0에서_100_5점_단위이고_글은_200자까지() {
        Guest guest = guest("review-input");
        long trip = trip(guest);
        long proposalId = unlocked(guest, trip, planner("review-input-planner"), "k-input");
        endTrip(trip, today.minusDays(1));

        expectError(() -> reviewService.write(guest.accountId, proposalId, new ReviewRequest(null, "")),
                ReviewErrorCode.INVALID_SCORE);
        expectError(() -> write(guest, proposalId, 101), ReviewErrorCode.INVALID_SCORE);
        expectError(() -> write(guest, proposalId, -5), ReviewErrorCode.INVALID_SCORE);
        expectError(() -> write(guest, proposalId, 33), ReviewErrorCode.INVALID_SCORE);
        expectError(() -> reviewService.write(guest.accountId, proposalId, new ReviewRequest(80, "가".repeat(201))),
                ReviewErrorCode.REVIEW_TEXT_TOO_LONG);
        assertThat(reviewCount(proposalId)).isZero();

        reviewService.write(guest.accountId, proposalId, new ReviewRequest(0, "가".repeat(200)));
        assertThat(reviewCount(proposalId)).isEqualTo(1);
    }

    @Test
    void 같은_제안서에_두_번_쓰면_409() {
        Guest guest = guest("review-twice");
        long trip = trip(guest);
        long proposalId = unlocked(guest, trip, planner("review-twice-planner"), "k-twice");
        endTrip(trip, today.minusDays(1));
        write(guest, proposalId, 90);

        expectError(() -> write(guest, proposalId, 70), ReviewErrorCode.ALREADY_REVIEWED);
        expectError(() -> reviewService.reviewTarget(guest.accountId, proposalId), ReviewErrorCode.ALREADY_REVIEWED);
        assertThat(reviewCount(proposalId)).isEqualTo(1);
    }

    @Test
    void 제안서에_붙는_후기는_그_현지가_받은_글_있는_최신_후기이고_연락처는_가린다() {
        long planner = planner("review-latest-planner");
        Guest a = guest("review-latest-a");
        Guest b = guest("review-latest-b");
        long tripA = trip(a);
        long tripB = trip(b);
        long pa = unlocked(a, tripA, planner, "k-latest-a");
        long pb = unlocked(b, tripB, planner, "k-latest-b");
        endTrip(tripA, today.minusDays(1));
        endTrip(tripB, today.minusDays(1));

        assertThat(latestReviewReader.findLatestReview(planner)).isEmpty();

        reviewService.write(a.accountId, pa, new ReviewRequest(90, "횟집 최고, 사장님 010-1234-5678"));
        reviewService.write(b.accountId, pb, new ReviewRequest(80, ""));

        String nickname = jdbcTemplate.queryForObject("select nickname from guest_profiles where id = ?",
                String.class, a.profileId);
        assertThat(latestReviewReader.findLatestReview(planner)).contains(new ReviewQuote(
                "횟집 최고, 사장님 [연락처]",
                nickname + " · 1인 · " + today.minusDays(2).getMonthValue() + "월 여행"));
    }

    @Test
    void 현지력은_사전_평균_50_가중치_5인_베이지안이고_같은_달_같은_현지는_한_번만_센다() {
        long planner = planner("review-score-planner");
        long untouched = planner("review-score-untouched");
        Guest a = guest("review-score-a");
        Guest b = guest("review-score-b");
        long tripA1 = trip(a);
        long tripA2 = trip(a);
        long tripB = trip(b);
        long a1 = unlocked(a, tripA1, planner, "k-a1");
        long a2 = unlocked(a, tripA2, planner, "k-a2");
        long b1 = unlocked(b, tripB, planner, "k-b1");
        endTrip(tripA1, today.minusDays(1));
        endTrip(tripA2, today.minusDays(1));
        endTrip(tripB, today.minusDays(1));

        write(a, a1, 100);
        write(a, a2, 0);
        write(b, b1, 95);

        Map<Long, LocalScore> scores = localScoreReader.getLocalScores(List.of(planner, untouched));
        assertThat(scores.get(planner)).isEqualTo(new LocalScore(Math.round((250f + 100 + 95) / 7), 2));
        assertThat(scores.get(untouched)).isEqualTo(new LocalScore(50, 0));
        assertThat(reviewCount(a2)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("select score_month from reviews where proposal_id = ?",
                LocalDate.class, a2)).isNull();
        assertThat(localScoreReader.getLocalScores(List.of())).isEmpty();
        assertThat(localScoreReader.getLocalScores(Arrays.asList(planner, null, planner)))
                .containsOnlyKeys(planner);
    }

    @Test
    void 같은_현지에게_동시에_후기를_써도_현지력에는_한_번만_반영된다() throws Exception {
        long planner = planner("review-race-planner");
        Guest guest = guest("review-race");
        List<Long> proposals = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            long trip = trip(guest);
            proposals.add(unlocked(guest, trip, planner, "k-race-" + i));
            endTrip(trip, today.minusDays(1));
        }

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        for (long proposalId : proposals) {
            futures.add(pool.submit(() -> {
                start.await();
                write(guest, proposalId, 100);
                return null;
            }));
        }
        start.countDown();
        for (Future<?> future : futures) {
            future.get();
        }
        pool.shutdown();

        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from reviews where planner_id = ?", Long.class, planner)).isEqualTo(2);
        assertThat(localScoreReader.getLocalScores(List.of(planner)).get(planner).ratingCount()).isEqualTo(1);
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

    void write(Guest guest, long proposalId, int score) {
        reviewService.write(guest.accountId, proposalId, new ReviewRequest(score, ""));
    }

    long reviewCount(long proposalId) {
        return jdbcTemplate.queryForObject("select count(*) from reviews where proposal_id = ?", Long.class,
                proposalId);
    }

    static void expectNotOpen(Runnable call, String message) {
        assertThatThrownBy(call::run)
                .isInstanceOf(ApiException.class)
                .satisfies(e -> {
                    ErrorCode code = ((ApiException) e).errorCode();
                    assertThat(code.code()).isEqualTo(ReviewErrorCode.REVIEW_NOT_OPEN.code());
                    assertThat(code.status()).isEqualTo(ReviewErrorCode.REVIEW_NOT_OPEN.status());
                    assertThat(code.message()).isEqualTo(message);
                });
    }

    static void expectError(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run)
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
