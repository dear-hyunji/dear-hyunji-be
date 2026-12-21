package com.dearhyunji.planner.subscription.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class SubscriptionRenewalScheduler {

    private static final Logger log = LoggerFactory.getLogger(SubscriptionRenewalScheduler.class);

    private final SubscriptionRenewalBatch batch;
    private final Clock clock;

    public SubscriptionRenewalScheduler(SubscriptionRenewalBatch batch, Clock clock) {
        this.batch = batch;
        this.clock = clock;
    }

    // 조회 Port는 배치 전이라도 시각으로 만료를 판단하므로 1분 지연은 수수료·화면에 영향을 주지 않는다.
    @Scheduled(cron = "30 * * * * *", zone = "Asia/Seoul")
    public void run() {
        SubscriptionRenewalBatch.Result result = batch.run(LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS));
        if (result.changed()) {
            log.info("subscription renewal batch renewed={} expired={} failed={}",
                    result.renewed(), result.expired(), result.failed());
        }
    }
}
