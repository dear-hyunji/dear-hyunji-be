package com.dearhyunji.guest.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.ErrorCode;
import com.dearhyunji.common.idempotency.IdempotencyErrorCode;
import com.dearhyunji.common.idempotency.IdempotencyKey;
import com.dearhyunji.guest.payment.domain.PaymentErrorCode;
import com.dearhyunji.guest.payment.dto.PaymentResponse;
import com.dearhyunji.guest.payment.gateway.PaymentApproval;
import com.dearhyunji.guest.payment.gateway.PaymentGateway;
import com.dearhyunji.guest.payment.service.PaymentRecoveryBatch;
import com.dearhyunji.guest.payment.service.PaymentService;
import com.dearhyunji.guest.wallet.service.WalletBalance;
import com.dearhyunji.guest.wallet.service.WalletLedgerService;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
class PaymentServiceTest {

    @Autowired
    PaymentService paymentService;

    @Autowired
    PaymentRecoveryBatch paymentRecoveryBatch;

    @Autowired
    WalletLedgerService walletLedgerService;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @MockitoSpyBean
    PaymentGateway paymentGateway;

    private static final LocalDateTime LONG_AGO = LocalDateTime.of(2000, 1, 1, 0, 0);

    private String packageId;

    @BeforeEach
    void setUp() {
        packageId = String.valueOf(jdbcTemplate.queryForObject(
                "select min(id) from charge_packages where active = true and stamps = 100", Long.class));
    }

    @Test
    void pgRejectionFailsPaymentWithoutLedger() {
        Guest guest = guest("pay-svc-rejected");
        doReturn(PaymentApproval.rejected()).when(paymentGateway).approve(anyString(), anyLong());
        IdempotencyKey key = newKey();

        expectError(() -> paymentService.pay(guest.accountId(), key, packageId), PaymentErrorCode.PAYMENT_FAILED);

        assertThat(statusOf(guest, key)).isEqualTo("FAILED");
        assertThat(ledgerCount(guest)).isZero();
        assertThat(walletLedgerService.balance(guest.profileId())).isEqualTo(new WalletBalance(0, 0));
    }

    @Test
    void amountMismatchFailsPayment() {
        Guest guest = guest("pay-svc-mismatch");
        doReturn(PaymentApproval.approved("pg-mismatch", 100)).when(paymentGateway).approve(anyString(), anyLong());
        IdempotencyKey key = newKey();

        expectError(() -> paymentService.pay(guest.accountId(), key, packageId), PaymentErrorCode.PAYMENT_FAILED);

        assertThat(statusOf(guest, key)).isEqualTo("FAILED");
        assertThat(ledgerCount(guest)).isZero();
    }

    @Test
    void gatewayErrorLeavesPaymentUnknown() {
        Guest guest = guest("pay-svc-error");
        doThrow(new IllegalStateException("timeout")).when(paymentGateway).approve(anyString(), anyLong());
        IdempotencyKey key = newKey();

        expectError(() -> paymentService.pay(guest.accountId(), key, packageId),
                PaymentErrorCode.PAYMENT_RESULT_UNKNOWN);

        assertThat(statusOf(guest, key)).isEqualTo("UNKNOWN");
        assertThat(ledgerCount(guest)).isZero();
    }

    @Test
    void unknownPaymentIsConfirmedByPgInquiryOnSameKeyRetry() {
        Guest guest = guest("pay-svc-unknown-approved");
        doThrow(new IllegalStateException("timeout")).when(paymentGateway).approve(anyString(), anyLong());
        IdempotencyKey key = newKey();
        expectError(() -> paymentService.pay(guest.accountId(), key, packageId),
                PaymentErrorCode.PAYMENT_RESULT_UNKNOWN);

        doReturn(PaymentApproval.approved("pg-after-timeout", 10000)).when(paymentGateway).inquire(anyString());
        PaymentResponse retried = paymentService.pay(guest.accountId(), key, packageId);

        verify(paymentGateway, times(1)).approve(anyString(), anyLong());
        assertThat(statusOf(guest, key)).isEqualTo("CONFIRMED");
        assertThat(retried.wallet().paid()).isEqualTo(100);
        assertThat(ledgerCount(guest)).isEqualTo(2);
    }

    @Test
    void unknownPaymentFailsWhenPgHasNoApproval() {
        Guest guest = guest("pay-svc-unknown-rejected");
        doThrow(new IllegalStateException("timeout")).when(paymentGateway).approve(anyString(), anyLong());
        IdempotencyKey key = newKey();
        expectError(() -> paymentService.pay(guest.accountId(), key, packageId),
                PaymentErrorCode.PAYMENT_RESULT_UNKNOWN);

        doReturn(PaymentApproval.rejected()).when(paymentGateway).inquire(anyString());
        expectError(() -> paymentService.pay(guest.accountId(), key, packageId), PaymentErrorCode.PAYMENT_FAILED);

        assertThat(statusOf(guest, key)).isEqualTo("FAILED");
        assertThat(ledgerCount(guest)).isZero();
    }

    @Test
    void unknownPaymentStaysUnknownWhenInquiryAlsoFails() {
        Guest guest = guest("pay-svc-unknown-again");
        doThrow(new IllegalStateException("timeout")).when(paymentGateway).approve(anyString(), anyLong());
        doThrow(new IllegalStateException("timeout")).when(paymentGateway).inquire(anyString());
        IdempotencyKey key = newKey();
        expectError(() -> paymentService.pay(guest.accountId(), key, packageId),
                PaymentErrorCode.PAYMENT_RESULT_UNKNOWN);

        expectError(() -> paymentService.pay(guest.accountId(), key, packageId),
                PaymentErrorCode.PAYMENT_RESULT_UNKNOWN);

        assertThat(statusOf(guest, key)).isEqualTo("UNKNOWN");
        assertThat(ledgerCount(guest)).isZero();
    }

    @Test
    void concurrentRetriesOfUnknownPaymentCreditOnce() throws Exception {
        Guest guest = guest("pay-svc-unknown-race");
        doThrow(new IllegalStateException("timeout")).when(paymentGateway).approve(anyString(), anyLong());
        IdempotencyKey key = newKey();
        expectError(() -> paymentService.pay(guest.accountId(), key, packageId),
                PaymentErrorCode.PAYMENT_RESULT_UNKNOWN);
        doReturn(PaymentApproval.approved("pg-unknown-race", 10000)).when(paymentGateway).inquire(anyString());

        int requests = 5;
        ExecutorService executor = Executors.newFixedThreadPool(requests);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<PaymentResponse>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < requests; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return paymentService.pay(guest.accountId(), key, packageId);
                }));
            }
            start.countDown();
            for (Future<PaymentResponse> future : futures) {
                assertThat(future.get().wallet().paid()).isEqualTo(100);
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(ledgerCount(guest)).isEqualTo(2);
        assertThat(walletLedgerService.balance(guest.profileId())).isEqualTo(new WalletBalance(100, 10));
    }

    @Test
    void failedKeyKeepsFailingWithoutCallingPgAgain() {
        Guest guest = guest("pay-svc-failed-replay");
        doReturn(PaymentApproval.rejected()).when(paymentGateway).approve(anyString(), anyLong());
        IdempotencyKey key = newKey();
        expectError(() -> paymentService.pay(guest.accountId(), key, packageId), PaymentErrorCode.PAYMENT_FAILED);

        doReturn(PaymentApproval.approved("pg-late", 10000)).when(paymentGateway).approve(anyString(), anyLong());
        expectError(() -> paymentService.pay(guest.accountId(), key, packageId), PaymentErrorCode.PAYMENT_FAILED);

        verify(paymentGateway, times(1)).approve(anyString(), anyLong());
        assertThat(ledgerCount(guest)).isZero();
        PaymentResponse retried = paymentService.pay(guest.accountId(), newKey(), packageId);
        assertThat(retried.wallet().paid()).isEqualTo(100);
    }

    @Test
    void concurrentRequestsWithSameKeyChargeOnce() throws Exception {
        Guest guest = guest("pay-svc-race");
        IdempotencyKey key = newKey();

        int requests = 10;
        ExecutorService executor = Executors.newFixedThreadPool(requests);
        CountDownLatch start = new CountDownLatch(1);
        Set<String> paymentIds = ConcurrentHashMap.newKeySet();
        AtomicInteger success = new AtomicInteger();
        AtomicInteger inProgress = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < requests; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    try {
                        paymentIds.add(paymentService.pay(guest.accountId(), key, packageId).paymentId());
                        success.incrementAndGet();
                    } catch (ApiException e) {
                        if (e.errorCode() == IdempotencyErrorCode.IDEMPOTENCY_IN_PROGRESS) {
                            inProgress.incrementAndGet();
                        } else {
                            throw e;
                        }
                    }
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

        assertThat(paymentIds).hasSize(1);
        assertThat(success.get() + inProgress.get()).isEqualTo(requests);
        assertThat(jdbcTemplate.queryForObject(
                "select count(*) from payments where guest_profile_id = ?", Integer.class, guest.profileId()))
                .isEqualTo(1);
        assertThat(ledgerCount(guest)).isEqualTo(2);
        assertThat(walletLedgerService.balance(guest.profileId())).isEqualTo(new WalletBalance(100, 10));
    }

    @Test
    void staleRequestedPaymentIsConfirmedByPgInquiryOnSameKeyRetry() {
        Guest guest = guest("pay-svc-stale-approved");
        IdempotencyKey key = crashAfterPg(guest, true);
        leaveRequested(guest, key, LONG_AGO);

        PaymentResponse retried = paymentService.pay(guest.accountId(), key, packageId);

        verify(paymentGateway, times(1)).approve(anyString(), anyLong());
        assertThat(statusOf(guest, key)).isEqualTo("CONFIRMED");
        assertThat(retried.wallet().paid()).isEqualTo(100);
        assertThat(ledgerCount(guest)).isEqualTo(2);
    }

    @Test
    void recentRequestedPaymentStaysInProgressWithoutPgInquiry() {
        Guest guest = guest("pay-svc-recent-requested");
        IdempotencyKey key = crashAfterPg(guest, true);
        leaveRequested(guest, key, null);

        expectError(() -> paymentService.pay(guest.accountId(), key, packageId),
                IdempotencyErrorCode.IDEMPOTENCY_IN_PROGRESS);

        verify(paymentGateway, never()).inquire(anyString());
        assertThat(statusOf(guest, key)).isEqualTo("REQUESTED");
        assertThat(ledgerCount(guest)).isZero();
    }

    @Test
    void recoveryBatchSettlesStalePaymentsByPgInquiryOnce() {
        Guest approved = guest("pay-batch-approved");
        IdempotencyKey approvedKey = crashAfterPg(approved, true);
        leaveRequested(approved, approvedKey, LONG_AGO);
        Guest rejected = guest("pay-batch-rejected");
        IdempotencyKey rejectedKey = crashAfterPg(rejected, false);
        leaveRequested(rejected, rejectedKey, LONG_AGO);

        paymentRecoveryBatch.run(LONG_AGO.plusMinutes(10));
        paymentRecoveryBatch.run(LONG_AGO.plusMinutes(10));

        assertThat(statusOf(approved, approvedKey)).isEqualTo("CONFIRMED");
        assertThat(ledgerCount(approved)).isEqualTo(2);
        assertThat(walletLedgerService.balance(approved.profileId())).isEqualTo(new WalletBalance(100, 10));
        assertThat(statusOf(rejected, rejectedKey)).isEqualTo("FAILED");
        assertThat(ledgerCount(rejected)).isZero();
        verify(paymentGateway, times(2)).approve(anyString(), anyLong());
    }

    @Test
    void recoveryBatchKeepsPaymentOpenUntilPgAnswers() {
        Guest guest = guest("pay-batch-pg-down");
        IdempotencyKey key = crashAfterPg(guest, true);
        leaveRequested(guest, key, LONG_AGO);
        doThrow(new IllegalStateException("timeout")).when(paymentGateway).inquire(anyString());

        paymentRecoveryBatch.run(LONG_AGO.plusMinutes(10));

        assertThat(statusOf(guest, key)).isEqualTo("UNKNOWN");
        assertThat(ledgerCount(guest)).isZero();
        assertThat(jdbcTemplate.queryForObject(
                "select updated_at from payments where guest_profile_id = ? and idempotency_key = ?",
                LocalDateTime.class, guest.profileId(), key.value())).isAfter(asStored(LONG_AGO.plusDays(1)));

        doReturn(PaymentApproval.approved("pg-after-outage", 10000)).when(paymentGateway).inquire(anyString());
        jdbcTemplate.update("update payments set updated_at = ? where guest_profile_id = ? and idempotency_key = ?",
                asStored(LONG_AGO), guest.profileId(), key.value());
        paymentRecoveryBatch.run(LONG_AGO.plusMinutes(10));

        assertThat(statusOf(guest, key)).isEqualTo("CONFIRMED");
        assertThat(ledgerCount(guest)).isEqualTo(2);
    }

    @Test
    void recoveryBatchSkipsPaymentsStillWithinPgWait() {
        Guest guest = guest("pay-batch-recent");
        IdempotencyKey key = crashAfterPg(guest, true);
        leaveRequested(guest, key, LONG_AGO);

        paymentRecoveryBatch.run(LONG_AGO.plusSeconds(30));

        verify(paymentGateway, never()).inquire(anyString());
        assertThat(statusOf(guest, key)).isEqualTo("REQUESTED");
    }

    private IdempotencyKey crashAfterPg(Guest guest, boolean pgApproved) {
        doAnswer(invocation -> {
            if (pgApproved) {
                invocation.callRealMethod();
            }
            throw new IllegalStateException("server stopped before saving PG result");
        }).when(paymentGateway).approve(anyString(), anyLong());
        IdempotencyKey key = newKey();
        expectError(() -> paymentService.pay(guest.accountId(), key, packageId),
                PaymentErrorCode.PAYMENT_RESULT_UNKNOWN);
        return key;
    }

    private void leaveRequested(Guest guest, IdempotencyKey key, LocalDateTime updatedAt) {
        if (updatedAt == null) {
            jdbcTemplate.update("update payments set status = 'REQUESTED' where guest_profile_id = ? and idempotency_key = ?",
                    guest.profileId(), key.value());
            return;
        }
        jdbcTemplate.update("update payments set status = 'REQUESTED', updated_at = ? "
                + "where guest_profile_id = ? and idempotency_key = ?", asStored(updatedAt), guest.profileId(), key.value());
    }

    private static LocalDateTime asStored(LocalDateTime time) {
        return time.atZone(ZoneId.systemDefault()).withZoneSameInstant(TimeConfig.BUSINESS_ZONE).toLocalDateTime();
    }

    private Guest guest(String providerId) {
        long profileId = guestFixture.guestProfile(providerId);
        long accountId = jdbcTemplate.queryForObject(
                "select account_id from guest_profiles where id = ?", Long.class, profileId);
        return new Guest(accountId, profileId);
    }

    private String statusOf(Guest guest, IdempotencyKey key) {
        return jdbcTemplate.queryForObject(
                "select status from payments where guest_profile_id = ? and idempotency_key = ?",
                String.class, guest.profileId(), key.value());
    }

    private int ledgerCount(Guest guest) {
        return jdbcTemplate.queryForObject(
                "select count(*) from wallet_ledger_entries e join wallets w on w.id = e.wallet_id "
                        + "where w.guest_profile_id = ?",
                Integer.class, guest.profileId());
    }

    private static IdempotencyKey newKey() {
        return IdempotencyKey.from(UUID.randomUUID().toString());
    }

    private static void expectError(Runnable call, ErrorCode code) {
        assertThatThrownBy(call::run)
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(code));
    }

    private record Guest(long accountId, long profileId) {
    }
}
