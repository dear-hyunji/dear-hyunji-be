package com.dearhyunji.guest.triprequest.service;

import java.time.Clock;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class TripRequestStatusScheduler {

    private static final Logger log = LoggerFactory.getLogger(TripRequestStatusScheduler.class);

    private final TripRequestStatusBatch batch;
    private final Clock clock;

    public TripRequestStatusScheduler(TripRequestStatusBatch batch, Clock clock) {
        this.batch = batch;
        this.clock = clock;
    }

    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    public void run() {
        TripRequestStatusBatch.Result result = batch.run(LocalDateTime.now(clock));
        if (result.changed()) {
            log.info("trip request status batch closed={} traveled={} ended={}",
                    result.closed(), result.traveled(), result.ended());
        }
    }
}
