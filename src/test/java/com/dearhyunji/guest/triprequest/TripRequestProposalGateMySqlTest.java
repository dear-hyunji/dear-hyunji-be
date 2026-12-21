package com.dearhyunji.guest.triprequest;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.triprequest.service.TripRequestStatusBatch;
import com.dearhyunji.support.MySqlContainerConfig;

@Import(MySqlContainerConfig.class)
@TestPropertySource(properties = "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver")
class TripRequestProposalGateMySqlTest extends TripRequestProposalGateTest {

    @Autowired
    TripRequestStatusBatch batch;

    @Test
    void 제출_잠금을_잡은_동안_자동_마감은_기다렸다가_마감한다() throws Exception {
        LocalDate start = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(2);
        long requestId = request("gate-race", start);
        long rowId = regionRow(requestId);
        long planner = planner("gate-planner-race");
        LocalDateTime afterClose = start.plusDays(1).atTime(23, 59, 30);

        ExecutorService executor = Executors.newSingleThreadExecutor();
        ExecutorService closer = Executors.newSingleThreadExecutor();
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        try {
            Future<?> proposal = executor.submit(() -> new TransactionTemplate(transactionManager)
                    .executeWithoutResult(tx -> {
                        gate.checkAndLockForProposalSubmission(rowId, planner);
                        locked.countDown();
                        await(release);
                    }));
            assertThat(locked.await(5, TimeUnit.SECONDS)).isTrue();

            Future<TripRequestStatusBatch.Result> closing = closer.submit(() -> batch.run(afterClose));
            Thread.sleep(500);
            assertThat(closing.isDone()).isFalse();

            release.countDown();
            proposal.get(5, TimeUnit.SECONDS);
            assertThat(closing.get(10, TimeUnit.SECONDS).closed()).isPositive();
        } finally {
            release.countDown();
            executor.shutdownNow();
            closer.shutdownNow();
        }
        assertThat(jdbcTemplate.queryForObject("select status from trip_requests where id = ?", String.class,
                requestId)).isEqualTo("CLOSED");
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
