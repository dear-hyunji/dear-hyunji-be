package com.dearhyunji.guest.payment.service;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.idempotency.IdempotencyErrorCode;
import com.dearhyunji.common.idempotency.IdempotencyKey;
import com.dearhyunji.guest.payment.domain.ChargePackage;
import com.dearhyunji.guest.payment.domain.Payment;
import com.dearhyunji.guest.payment.domain.PaymentErrorCode;
import com.dearhyunji.guest.payment.domain.PaymentStatus;
import com.dearhyunji.guest.payment.dto.PaymentResponse;
import com.dearhyunji.guest.payment.gateway.PaymentApproval;
import com.dearhyunji.guest.payment.gateway.PaymentGateway;
import com.dearhyunji.guest.payment.repository.ChargePackageRepository;
import com.dearhyunji.guest.payment.repository.PaymentRepository;
import com.dearhyunji.guest.profile.domain.GuestProfileErrorCode;
import com.dearhyunji.guest.profile.repository.GuestProfileRepository;
import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.dto.WalletResponse;
import com.dearhyunji.guest.wallet.service.WalletLedgerService;

@Service
public class PaymentService {

    private final PaymentRepository paymentRepository;
    private final ChargePackageRepository chargePackageRepository;
    private final GuestProfileRepository guestProfileRepository;
    private final WalletLedgerService walletLedgerService;
    private final PaymentGateway paymentGateway;
    private final TransactionTemplate readTransaction;
    private final TransactionTemplate writeTransaction;
    private final Clock clock;

    public PaymentService(PaymentRepository paymentRepository,
            ChargePackageRepository chargePackageRepository,
            GuestProfileRepository guestProfileRepository,
            WalletLedgerService walletLedgerService,
            PaymentGateway paymentGateway,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this.paymentRepository = paymentRepository;
        this.chargePackageRepository = chargePackageRepository;
        this.guestProfileRepository = guestProfileRepository;
        this.walletLedgerService = walletLedgerService;
        this.paymentGateway = paymentGateway;
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setReadOnly(true);
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    public PaymentResponse pay(long accountId, IdempotencyKey key, String packageId) {
        long guestProfileId = guestProfileId(accountId);
        String requestHash = IdempotencyKey.requestHash("packageId=" + packageId);

        Payment existing = find(guestProfileId, key);
        if (existing != null) {
            return replay(existing, requestHash);
        }

        Payment requested;
        try {
            requested = writeTransaction.execute(status -> request(guestProfileId, key, packageId, requestHash));
        } catch (DataIntegrityViolationException duplicated) {
            Payment raced = find(guestProfileId, key);
            if (raced == null) {
                throw duplicated;
            }
            return replay(raced, requestHash);
        }

        PaymentApproval approval = approve(requested);
        PaymentStatus status = writeTransaction.execute(tx -> settle(requested.getId(), approval));
        if (status != PaymentStatus.CONFIRMED) {
            throw new ApiException(PaymentErrorCode.PAYMENT_FAILED);
        }
        return result(requested);
    }

    private long guestProfileId(long accountId) {
        return readTransaction.execute(status -> guestProfileRepository.findByAccountId(accountId)
                .orElseThrow(() -> new ApiException(GuestProfileErrorCode.SETUP_REQUIRED))
                .getId());
    }

    private Payment find(long guestProfileId, IdempotencyKey key) {
        return readTransaction.execute(status -> paymentRepository
                .findByGuestProfileIdAndIdempotencyKey(guestProfileId, key.value())
                .orElse(null));
    }

    private Payment request(long guestProfileId, IdempotencyKey key, String packageId, String requestHash) {
        ChargePackage chargePackage = activePackage(packageId);
        Payment payment = Payment.request(guestProfileId, chargePackage, key.value(), requestHash, now());
        return paymentRepository.saveAndFlush(payment);
    }

    private ChargePackage activePackage(String packageId) {
        long id;
        try {
            id = Long.parseLong(packageId == null ? "" : packageId.strip());
        } catch (NumberFormatException e) {
            throw new ApiException(PaymentErrorCode.UNKNOWN_PACKAGE);
        }
        return chargePackageRepository.findByIdAndActiveTrue(id)
                .orElseThrow(() -> new ApiException(PaymentErrorCode.UNKNOWN_PACKAGE));
    }

    private PaymentApproval approve(Payment payment) {
        try {
            return paymentGateway.approve("pay-" + payment.getId(), payment.getAmountWon());
        } catch (RuntimeException e) {
            return PaymentApproval.rejected();
        }
    }

    private PaymentStatus settle(long paymentId, PaymentApproval approval) {
        Payment payment = paymentRepository.findByIdForUpdate(paymentId).orElseThrow();
        if (payment.getStatus() != PaymentStatus.REQUESTED) {
            return payment.getStatus();
        }
        if (!approval.approved() || approval.approvedAmountWon() != payment.getAmountWon()) {
            payment.fail(now());
            return payment.getStatus();
        }
        payment.confirm(approval.pgPaymentKey(), now());
        walletLedgerService.credit(payment.getGuestProfileId(), LedgerKind.CHARGE, payment.getStamps(), payment.getId());
        if (payment.getBonusStamps() > 0) {
            walletLedgerService.credit(payment.getGuestProfileId(), LedgerKind.BONUS,
                    payment.getBonusStamps(), payment.getId());
        }
        return payment.getStatus();
    }

    private PaymentResponse replay(Payment payment, String requestHash) {
        if (!payment.matchesRequest(requestHash)) {
            throw new ApiException(IdempotencyErrorCode.IDEMPOTENCY_KEY_REUSED);
        }
        return switch (payment.getStatus()) {
            case CONFIRMED -> result(payment);
            case FAILED -> throw new ApiException(PaymentErrorCode.PAYMENT_FAILED);
            case REQUESTED -> throw new ApiException(IdempotencyErrorCode.IDEMPOTENCY_IN_PROGRESS);
        };
    }

    private PaymentResponse result(Payment payment) {
        WalletResponse wallet = WalletResponse.from(walletLedgerService.balance(payment.getGuestProfileId()));
        return new PaymentResponse(String.valueOf(payment.getId()), PaymentStatus.CONFIRMED, wallet);
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }
}
