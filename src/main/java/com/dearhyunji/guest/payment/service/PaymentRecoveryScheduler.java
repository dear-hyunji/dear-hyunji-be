package com.dearhyunji.guest.payment.service;

import java.time.Clock;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class PaymentRecoveryScheduler {

    private static final Logger log = LoggerFactory.getLogger(PaymentRecoveryScheduler.class);

    private final PaymentRecoveryBatch batch;
    private final Clock clock;

    public PaymentRecoveryScheduler(PaymentRecoveryBatch batch, Clock clock) {
        this.batch = batch;
        this.clock = clock;
    }

    @Scheduled(cron = "15 * * * * *", zone = "Asia/Seoul")
    public void run() {
        PaymentRecoveryBatch.Result result = batch.run(LocalDateTime.now(clock));
        if (result.changed()) {
            log.info("payment recovery batch confirmed={} failed={} unresolved={}",
                    result.confirmed(), result.failed(), result.unresolved());
        }
    }
}
