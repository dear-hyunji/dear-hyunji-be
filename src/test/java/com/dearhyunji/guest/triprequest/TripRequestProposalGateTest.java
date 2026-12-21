package com.dearhyunji.guest.triprequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.common.exception.ErrorCode;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.triprequest.domain.TripRequestErrorCode;
import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.repository.TripRequestRepository;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.guest.triprequest.service.port.ProposalEligibility;
import com.dearhyunji.guest.triprequest.service.port.ProposalEligibility.Reason;
import com.dearhyunji.guest.triprequest.service.port.ProposalTarget;
import com.dearhyunji.guest.triprequest.service.port.TripRequestProposalGate;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
class TripRequestProposalGateTest {

    @Autowired
    TripRequestProposalGate gate;

    @Autowired
    TripRequestCommandService commandService;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Autowired
    TripRequestRepository tripRequestRepository;

    LocalDate base;

    @BeforeEach
    void setUp() {
        base = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(30);
    }

    @Test
    void 다른_플래너는_모집_중인_권역_줄에_제안할_수_있다() {
        long rowId = regionRow(request("gate-owner-ok", base));
        long planner = planner("gate-planner-ok");

        ProposalEligibility eligibility = gate.canPropose(rowId, planner);

        assertThat(eligibility.allowed()).isTrue();
        assertThat(eligibility.reason()).isEqualTo(Reason.ALLOWED);
        assertThat(eligibility.requestStatus()).isEqualTo(TripRequestStatus.OPEN);
    }

    @Test
    void 자기_의뢰서와_마감된_의뢰서와_없는_줄은_막는다() {
        long requestId = request("gate-self", base);
        long rowId = regionRow(requestId);
        long self = plannerOf(accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, "gate-self"));
        long other = planner("gate-planner-denied");

        assertThat(gate.canPropose(rowId, self).reason()).isEqualTo(Reason.OWN_REQUEST);
        assertThat(gate.canPropose(Long.MAX_VALUE, other).reason()).isEqualTo(Reason.REQUEST_NOT_FOUND);

        jdbcTemplate.update("update trip_requests set status = 'CLOSED' where id = ?", requestId);
        ProposalEligibility closed = gate.canPropose(rowId, other);
        assertThat(closed.allowed()).isFalse();
        assertThat(closed.reason()).isEqualTo(Reason.REQUEST_CLOSED);
        assertThat(closed.requestStatus()).isEqualTo(TripRequestStatus.CLOSED);
    }

    @Test
    void 마감_시각이_지났으면_배치_전이라도_마감으로_본다() {
        long requestId = request("gate-due", base);
        long rowId = regionRow(requestId);
        jdbcTemplate.update("update trip_requests set auto_close_at = ? where id = ?",
                TripRequestStatusBatchTest.asStored(LocalDateTime.now(TimeConfig.BUSINESS_ZONE).minusMinutes(1)), requestId);

        assertThat(gate.canPropose(rowId, planner("gate-planner-due")).reason()).isEqualTo(Reason.REQUEST_CLOSED);
    }

    @Test
    void 제출용_잠금은_호출자_트랜잭션_안에서만_쓴다() {
        long rowId = regionRow(request("gate-tx", base));
        long planner = planner("gate-planner-tx");

        assertThatThrownBy(() -> gate.checkAndLockForProposalSubmission(rowId, planner))
                .isInstanceOf(IllegalTransactionStateException.class);

        ProposalTarget target = inTransaction(() -> gate.checkAndLockForProposalSubmission(rowId, planner));
        assertThat(target.tripRequestRegionId()).isEqualTo(rowId);
        assertThat(target.regionId()).isEqualTo(guestFixture.travelZoneId());
        assertThat(target.startDate()).isEqualTo(base);
        assertThat(target.endDate()).isEqualTo(base.plusDays(1));
    }

    @Test
    void 제출용_잠금은_마감이면_409_자기_의뢰서면_403() {
        long requestId = request("gate-lock-self", base);
        long rowId = regionRow(requestId);
        long self = plannerOf(accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, "gate-lock-self"));
        long other = planner("gate-planner-lock");

        expectError(() -> inTransaction(() -> gate.checkAndLockForProposalSubmission(rowId, self)),
                TripRequestErrorCode.SELF_PROPOSAL);
        jdbcTemplate.update("update trip_requests set status = 'CLOSED' where id = ?", requestId);
        expectError(() -> inTransaction(() -> gate.checkAndLockForProposalSubmission(rowId, other)),
                TripRequestErrorCode.REQUEST_CLOSED);
    }

    @Test
    void 제출_잠금은_같은_트랜잭션에서_먼저_읽은_의뢰서가_있어도_수정된_최신_권역_줄로_판단한다() throws Exception {
        long requestId = request("gate-refresh", base);
        long oldRowId = regionRow(requestId);
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, "gate-refresh");
        long planner = planner("gate-planner-refresh");
        LocalDate moved = base.plusDays(3);

        ExecutorService editor = Executors.newSingleThreadExecutor();
        try {
            new TransactionTemplate(transactionManager).executeWithoutResult(tx -> {
                assertThat(tripRequestRepository.findById(requestId).orElseThrow().getRegions()).hasSize(1);
                long newRowId;
                try {
                    newRowId = editor.submit(() -> {
                        commandService.revise(accountId, requestId, new TripRequestInput(
                                List.of(new TripRegionInput(String.valueOf(guestFixture.travelZoneId()), moved,
                                        moved.plusDays(1))),
                                1, 1, List.of("먹거리"), 100000, List.of(), "", List.of(), null));
                        return regionRow(requestId);
                    }).get();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }

                expectError(() -> gate.checkAndLockForProposalSubmission(oldRowId, planner),
                        CommonErrorCode.NOT_FOUND);
                ProposalTarget target = gate.checkAndLockForProposalSubmission(newRowId, planner);
                assertThat(target.tripRequestRegionId()).isEqualTo(newRowId);
                assertThat(target.startDate()).isEqualTo(moved);
                tx.setRollbackOnly();
            });
        } finally {
            editor.shutdownNow();
        }
    }

    long request(String providerId, LocalDate start) {
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, providerId);
        guestFixture.guestProfile(providerId);
        TripRequestInput input = new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(guestFixture.travelZoneId()), start, start.plusDays(1))),
                1, 1, List.of("먹거리"), 100000, List.of(), "", List.of(), null);
        return commandService.create(accountId, input);
    }

    long regionRow(long requestId) {
        return jdbcTemplate.queryForObject(
                "select min(id) from trip_request_regions where trip_request_id = ?", Long.class, requestId);
    }

    long planner(String providerId) {
        return plannerOf(accountLinkService.findOrCreateAccount(AuthProvider.NAVER, providerId));
    }

    long plannerOf(long accountId) {
        LocalDateTime now = LocalDateTime.now(TimeConfig.BUSINESS_ZONE);
        jdbcTemplate.update("insert into planner_profiles "
                        + "(account_id, region_id, onboarded_at, region_changed_at, created_at, updated_at) "
                        + "values (?, ?, ?, ?, ?, ?)",
                accountId, guestFixture.travelZoneId(), now, now, now, now);
        return jdbcTemplate.queryForObject("select id from planner_profiles where account_id = ?", Long.class,
                accountId);
    }

    <T> T inTransaction(java.util.function.Supplier<T> work) {
        return new TransactionTemplate(transactionManager).execute(status -> work.get());
    }

    static void expectError(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run)
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }
}
