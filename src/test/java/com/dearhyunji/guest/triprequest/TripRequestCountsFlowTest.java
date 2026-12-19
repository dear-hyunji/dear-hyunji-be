package com.dearhyunji.guest.triprequest;

import static org.assertj.core.api.Assertions.assertThat;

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
import com.dearhyunji.common.idempotency.IdempotencyKey;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.proposal.service.UnlockService;
import com.dearhyunji.guest.triprequest.dto.MyTripRequestResponse;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestCardResponse;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.guest.triprequest.service.TripRequestQueryService;
import com.dearhyunji.guest.triprequest.service.TripRequestQueryService.FeedSort;
import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.service.WalletLedgerService;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
class TripRequestCountsFlowTest {

    @Autowired
    TripRequestQueryService queryService;

    @Autowired
    TripRequestCommandService commandService;

    @Autowired
    UnlockService unlockService;

    @Autowired
    WalletLedgerService walletLedgerService;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    final LocalDate start = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(20);

    @Test
    void 내_의뢰서_목록과_피드에_받은_제안과_내가_연_제안서_수가_나온다() {
        long owner = guest("counts-owner");
        long other = guest("counts-other");

        long trip = request(owner);
        long empty = request(owner);
        long opened = proposal(trip, planner("counts-planner-1"), "SUBMITTED");
        long notOpened = proposal(trip, planner("counts-planner-2"), "SUBMITTED");
        proposal(trip, planner("counts-planner-3"), "DRAFT");
        long readOnly = proposal(trip, planner("counts-planner-4"), "SUBMITTED");
        // 상세만 연 제안서도 안 읽음에서 빠진다(받은 제안서 목록의 unread와 같은 기준).
        jdbcTemplate.update("insert into proposal_reads (guest_profile_id, proposal_id, read_at) "
                        + "select id, ?, ? from guest_profiles where account_id = ?",
                readOnly, LocalDateTime.now(TimeConfig.BUSINESS_ZONE), owner);
        long openedSlot = slot(opened);
        slot(notOpened);
        unlockService.unlockSlot(owner, IdempotencyKey.from("counts-owner-slot"), opened, openedSlot);
        unlockService.unlockAll(owner, IdempotencyKey.from("counts-owner-all"), opened);

        List<MyTripRequestResponse> mine = queryService.myRequests(owner);

        MyTripRequestResponse row = row(mine, trip);
        assertThat(row.proposalCount()).isEqualTo(3);
        assertThat(row.unreadCount()).isEqualTo(1);
        assertThat(row.unlockedCount()).isEqualTo(1);
        MyTripRequestResponse emptyRow = row(mine, empty);
        assertThat(emptyRow.proposalCount()).isZero();
        assertThat(emptyRow.unreadCount()).isZero();
        assertThat(emptyRow.unlockedCount()).isZero();
        assertThat(queryService.myRequests(other)).isEmpty();

        List<TripRequestCardResponse> feed = queryService
                .feed(guestFixture.travelZoneId(), FeedSort.LATEST, null, 100).items();
        assertThat(card(feed, trip).proposalCount()).isEqualTo(3);
        assertThat(card(feed, empty).proposalCount()).isZero();
    }

    long guest(String providerId) {
        long profileId = guestFixture.guestProfile(providerId);
        walletLedgerService.credit(profileId, LedgerKind.CHARGE, 100, null);
        return accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, providerId);
    }

    long request(long accountId) {
        return commandService.create(accountId, new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(guestFixture.travelZoneId()), start, start.plusDays(1))),
                1, 0, List.of("먹거리"), 0, List.of(), "", List.of(), null));
    }

    long proposal(long trip, long planner, String status) {
        long rowId = jdbcTemplate.queryForObject(
                "select min(id) from trip_request_regions where trip_request_id = ?", Long.class, trip);
        LocalDateTime now = LocalDateTime.now(TimeConfig.BUSINESS_ZONE);
        LocalDateTime submittedAt = "DRAFT".equals(status) ? null : now;
        jdbcTemplate.update("insert into proposals (planner_id, trip_request_id, trip_request_region_id, region_id, "
                        + "status, full_price, draft_content, first_submitted_at, submitted_at, created_at, updated_at) "
                        + "values (?, ?, ?, ?, ?, 4, '{}', ?, ?, ?, ?)",
                planner, trip, rowId, guestFixture.travelZoneId(), status, submittedAt, submittedAt, now, now);
        return jdbcTemplate.queryForObject(
                "select id from proposals where trip_request_region_id = ? and planner_id = ?", Long.class,
                rowId, planner);
    }

    long slot(long proposal) {
        jdbcTemplate.update("insert into proposal_slots (proposal_id, day_no, visit_date, sort_order, source, "
                        + "kakao_place_id, name, category, address_name, longitude, latitude, place_url, "
                        + "closed_days_source, visit_time, note, blind, owner_recommended, price, hint, response, "
                        + "created_at) values (?, 1, ?, 1, 'KAKAO_DIRECT', ?, '비밀카페', 'CAFE', '주소', 127.0, "
                        + "37.5, 'https://place.map.kakao.com/1', 'UNCONFIRMED', '10:00', '', true, false, 2, "
                        + "'바다뷰', '', ?)",
                proposal, start, "kakao-counts-" + proposal, LocalDateTime.now(TimeConfig.BUSINESS_ZONE));
        return jdbcTemplate.queryForObject("select id from proposal_slots where proposal_id = ?", Long.class,
                proposal);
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

    static MyTripRequestResponse row(List<MyTripRequestResponse> rows, long id) {
        return rows.stream().filter(r -> r.id().equals(String.valueOf(id))).findFirst().orElseThrow();
    }

    static TripRequestCardResponse card(List<TripRequestCardResponse> cards, long id) {
        return cards.stream().filter(c -> c.id().equals(String.valueOf(id))).findFirst().orElseThrow();
    }
}
