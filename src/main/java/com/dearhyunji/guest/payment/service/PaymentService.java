package com.dearhyunji.guest.payment.service;

import java.time.Clock;
import java.time.Duration;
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
import com.dearhyunji.guest.profile.service.port.GuestProfileReader;
import com.dearhyunji.guest.profile.service.port.GuestProfileSnapshot;
import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.dto.WalletResponse;
import com.dearhyunji.guest.wallet.service.WalletLedgerService;

@Service
public class PaymentService {

    public static final Duration STALE_AFTER = Duration.ofMinutes(1);

    private final PaymentRepository paymentRepository;
    private final ChargePackageRepository chargePackageRepository;
    private final GuestProfileReader guestProfileReader;
    private final WalletLedgerService walletLedgerService;
    private final PaymentGateway paymentGateway;
    private final TransactionTemplate readTransaction;
    private final TransactionTemplate writeTransaction;
    private final Clock clock;

    public PaymentService(PaymentRepository paymentRepository,
            ChargePackageRepository chargePackageRepository,
            GuestProfileReader guestProfileReader,
            WalletLedgerService walletLedgerService,
            PaymentGateway paymentGateway,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this.paymentRepository = paymentRepository;
        this.chargePackageRepository = chargePackageRepository;
        this.guestProfileReader = guestProfileReader;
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

        return finish(requested, approve(requested));
    }

    public PaymentStatus recover(long paymentId) {
        Payment payment = readTransaction.execute(status -> paymentRepository.findById(paymentId).orElseThrow());
        if (!payment.isOpen()) {
            return payment.getStatus();
        }
        PaymentApproval approval = inquire(payment);
        return writeTransaction.execute(tx -> settle(paymentId, approval));
    }

    private long guestProfileId(long accountId) {
        return guestProfileReader.findByAccountId(accountId)
                .map(GuestProfileSnapshot::guestProfileId)
                .orElseThrow(() -> new ApiException(GuestProfileErrorCode.SETUP_REQUIRED));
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
            return paymentGateway.approve(orderId(payment), payment.getAmountWon());
        } catch (RuntimeException e) {
            return null;
        }
    }

    private PaymentApproval inquire(Payment payment) {
        try {
            return paymentGateway.inquire(orderId(payment));
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static String orderId(Payment payment) {
        return "pay-" + payment.getId();
    }

    private PaymentResponse finish(Payment payment, PaymentApproval approval) {
        PaymentStatus status = writeTransaction.execute(tx -> settle(payment.getId(), approval));
        return switch (status) {
            case CONFIRMED -> result(payment);
            case FAILED -> throw new ApiException(PaymentErrorCode.PAYMENT_FAILED);
            case UNKNOWN -> throw new ApiException(PaymentErrorCode.PAYMENT_RESULT_UNKNOWN);
            case REQUESTED -> throw new ApiException(IdempotencyErrorCode.IDEMPOTENCY_IN_PROGRESS);
        };
    }

    private PaymentStatus settle(long paymentId, PaymentApproval approval) {
        Payment payment = paymentRepository.findByIdForUpdate(paymentId).orElseThrow();
        if (!payment.isOpen()) {
            return payment.getStatus();
        }
        if (approval == null) {
            if (payment.getStatus() == PaymentStatus.REQUESTED) {
                payment.markUnknown(now());
            }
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
            case REQUESTED -> {
                if (!payment.isOpenSince(now().minus(STALE_AFTER))) {
                    throw new ApiException(IdempotencyErrorCode.IDEMPOTENCY_IN_PROGRESS);
                }
                yield finish(payment, inquire(payment));
            }
            case UNKNOWN -> finish(payment, inquire(payment));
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
