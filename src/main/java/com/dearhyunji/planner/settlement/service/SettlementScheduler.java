package com.dearhyunji.planner.settlement.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class SettlementScheduler {

    private static final Logger log = LoggerFactory.getLogger(SettlementScheduler.class);

    private final SettlementBatch batch;
    private final Clock clock;

    public SettlementScheduler(SettlementBatch batch, Clock clock) {
        this.batch = batch;
        this.clock = clock;
    }

    // 자정 직후 원장 쓰기와 겹치지 않게 00:30에 어제까지 정산한다. app.scheduling.enabled=false면 돌지 않는다.
    @Scheduled(cron = "0 30 0 * * *", zone = "Asia/Seoul")
    public void run() {
        LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
        // Clock은 Asia/Seoul(TimeConfig)이라 now의 날짜가 정산 기준 날짜다.
        SettlementBatch.Result result = batch.run(now.toLocalDate(), now);
        if (result.changed()) {
            log.info("settlement batch created={} failed={}", result.created(), result.failed());
        }
        if (!result.incompleteDates().isEmpty()) {
            log.warn("settlement batch incomplete dates={}", result.incompleteDates());
        }
    }
}
