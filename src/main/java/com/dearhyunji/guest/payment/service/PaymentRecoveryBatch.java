package com.dearhyunji.guest.payment.service;

import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.dearhyunji.guest.payment.domain.PaymentStatus;
import com.dearhyunji.guest.payment.repository.PaymentRepository;

@Service
public class PaymentRecoveryBatch {

    public static final int BATCH_SIZE = 100;

    private static final Logger log = LoggerFactory.getLogger(PaymentRecoveryBatch.class);

    private final PaymentRepository paymentRepository;
    private final PaymentService paymentService;

    public PaymentRecoveryBatch(PaymentRepository paymentRepository, PaymentService paymentService) {
        this.paymentRepository = paymentRepository;
        this.paymentService = paymentService;
    }

    public Result run(LocalDateTime now) {
        List<Long> ids = paymentRepository.findIdsByStatusUpdatedBefore(
                List.of(PaymentStatus.REQUESTED, PaymentStatus.UNKNOWN),
                now.minus(PaymentService.STALE_AFTER),
                PageRequest.of(0, BATCH_SIZE));
        int confirmed = 0;
        int failed = 0;
        int unresolved = 0;
        for (long id : ids) {
            PaymentStatus status;
            try {
                status = paymentService.recover(id);
            } catch (RuntimeException e) {
                log.warn("payment recovery failed paymentId={}", id, e);
                unresolved++;
                continue;
            }
            switch (status) {
                case CONFIRMED -> confirmed++;
                case FAILED -> failed++;
                case REQUESTED, UNKNOWN -> unresolved++;
            }
        }
        return new Result(confirmed, failed, unresolved);
    }

    public record Result(int confirmed, int failed, int unresolved) {

        public boolean changed() {
            return confirmed + failed + unresolved > 0;
        }
    }
}
