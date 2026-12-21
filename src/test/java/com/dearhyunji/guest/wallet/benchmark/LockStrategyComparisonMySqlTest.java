package com.dearhyunji.guest.wallet.benchmark;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.service.WalletLedgerService;
import com.dearhyunji.support.GuestFixture;
import com.dearhyunji.support.MySqlContainerConfig;

/**
 * 대표 지표 A: 같은 지갑에 동시 차감 100건을 세 가지 잠금 방식으로 돌려 이중 차감 0건과 처리량을 비교한다.
 * 운영 코드(WalletLedgerService)는 비관적 잠금을 쓰고, 나머지 둘은 비교용으로 여기서만 구현한다.
 * 결과표는 build/reports/lock-strategy.md에 남는다. LOCK_BENCHMARK_ROUNDS로 반복 횟수를 늘린다.
 */
@ActiveProfiles("test")
@SpringBootTest
@Import(MySqlContainerConfig.class)
@TestPropertySource(properties = "spring.datasource.driver-class-name=com.mysql.cj.jdbc.Driver")
class LockStrategyComparisonMySqlTest {

    static final int REQUESTS = 100;
    static final int THREADS = 32;
    static final int MAX_RETRIES = 50;

    private static final List<String> REPORT = new ArrayList<>();

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    WalletLedgerService walletLedgerService;

    @Autowired
    PlatformTransactionManager transactionManager;

    enum Strategy {
        PESSIMISTIC("비관적 잠금 (SELECT … FOR UPDATE, 운영 방식)"),
        OPTIMISTIC("조건부 UPDATE + 재시도 (잔액 비교 CAS)"),
        ATOMIC("원자적 UPDATE (잔액 >= 차감액 조건)");

        final String label;

        Strategy(String label) {
            this.label = label;
        }
    }

    record Run(Strategy strategy, String scenario, int success, int rejected, int retries, int failures,
            long elapsedMillis, long finalBalance, long ledgerRows, boolean consistent) {

        double throughput() {
            return REQUESTS * 1000.0 / Math.max(1, elapsedMillis);
        }
    }

    @Test
    void 같은_지갑에_잔액보다_많은_동시_차감이_와도_세_방식_모두_이중_차감이_없다() throws Exception {
        int rounds = rounds();
        for (Strategy strategy : Strategy.values()) {
            List<Run> runs = new ArrayList<>();
            for (int round = 1; round <= rounds; round++) {
                runs.add(run(strategy, "잔액 50 · 요청 100", 50, "hot-" + strategy + "-" + round));
            }
            Run median = median(runs);
            assertThat(median.success()).isEqualTo(50);
            assertThat(median.rejected()).isEqualTo(50);
            assertThat(median.failures()).isZero();
            assertThat(median.finalBalance()).isZero();
            assertThat(median.ledgerRows()).isEqualTo(50);
            assertThat(runs).allMatch(Run::consistent);
            REPORT.add(row(median, rounds));
        }
    }

    @Test
    void 잔액이_충분하면_세_방식_모두_100건이_다_성공한다() throws Exception {
        int rounds = rounds();
        for (Strategy strategy : Strategy.values()) {
            List<Run> runs = new ArrayList<>();
            for (int round = 1; round <= rounds; round++) {
                runs.add(run(strategy, "잔액 200 · 요청 100", 200, "enough-" + strategy + "-" + round));
            }
            Run median = median(runs);
            assertThat(median.success()).isEqualTo(REQUESTS);
            assertThat(median.finalBalance()).isEqualTo(100);
            assertThat(runs).allMatch(Run::consistent);
            REPORT.add(row(median, rounds));
        }
    }

    @AfterAll
    static void writeReport() throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add("# 잠금 방식별 동시 차감 비교 (MySQL 8.4, 요청 " + REQUESTS + "건, 스레드 " + THREADS + ")");
        lines.add("");
        lines.add("| 방식 | 시나리오 | 성공 | 잔액 부족 | 재시도 | 오류 | 걸린 시간(ms, 중앙값) | 처리량(건/초) | 최종 잔액 | 원장 행 | 잔액=원장 합계 |");
        lines.add("|---|---|---|---|---|---|---|---|---|---|---|");
        lines.addAll(REPORT);
        Path out = Path.of("build", "reports", "lock-strategy.md");
        Files.createDirectories(out.getParent());
        Files.write(out, lines, StandardCharsets.UTF_8);
        lines.forEach(System.out::println);
    }

    private Run run(Strategy strategy, String scenario, long balance, String user) throws Exception {
        long guestProfileId = guestFixture.guestProfile(user);
        walletLedgerService.credit(guestProfileId, LedgerKind.CHARGE, balance, null);
        long walletId = jdbcTemplate.queryForObject("select id from wallets where guest_profile_id = ?", Long.class,
                guestProfileId);
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        AtomicInteger success = new AtomicInteger();
        AtomicInteger rejected = new AtomicInteger();
        AtomicInteger retries = new AtomicInteger();
        AtomicInteger failures = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < REQUESTS; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    try {
                        boolean spent = switch (strategy) {
                            case PESSIMISTIC -> tx.execute(status -> pessimistic(walletId));
                            case OPTIMISTIC -> optimistic(tx, walletId, retries);
                            case ATOMIC -> tx.execute(status -> atomic(walletId));
                        };
                        (Boolean.TRUE.equals(spent) ? success : rejected).incrementAndGet();
                    } catch (RuntimeException e) {
                        failures.incrementAndGet();
                    }
                    return null;
                }));
            }
            long began = System.nanoTime();
            start.countDown();
            for (Future<?> future : futures) {
                future.get();
            }
            long elapsed = (System.nanoTime() - began) / 1_000_000;
            long finalBalance = jdbcTemplate.queryForObject("select paid_balance from wallets where id = ?",
                    Long.class, walletId);
            long spendRows = jdbcTemplate.queryForObject(
                    "select count(*) from wallet_ledger_entries where wallet_id = ? and kind = 'UNLOCK_SLOT'",
                    Long.class, walletId);
            long ledgerSum = jdbcTemplate.queryForObject(
                    "select coalesce(sum(paid_delta), 0) from wallet_ledger_entries where wallet_id = ?",
                    Long.class, walletId);
            return new Run(strategy, scenario, success.get(), rejected.get(), retries.get(), failures.get(), elapsed,
                    finalBalance, spendRows, ledgerSum == finalBalance && finalBalance >= 0);
        } finally {
            executor.shutdownNow();
        }
    }

    private Boolean pessimistic(long walletId) {
        long balance = jdbcTemplate.queryForObject("select paid_balance from wallets where id = ? for update",
                Long.class, walletId);
        if (balance < 1) {
            return false;
        }
        jdbcTemplate.update("update wallets set paid_balance = ?, updated_at = ? where id = ?", balance - 1, now(),
                walletId);
        insertLedger(walletId, balance - 1);
        return true;
    }

    private boolean optimistic(TransactionTemplate tx, long walletId, AtomicInteger retries) {
        for (int attempt = 0; attempt <= MAX_RETRIES; attempt++) {
            Integer result = tx.execute(status -> {
                long balance = jdbcTemplate.queryForObject("select paid_balance from wallets where id = ?",
                        Long.class, walletId);
                if (balance < 1) {
                    return 0;
                }
                int updated = jdbcTemplate.update(
                        "update wallets set paid_balance = ?, updated_at = ? where id = ? and paid_balance = ?",
                        balance - 1, now(), walletId, balance);
                if (updated == 0) {
                    return -1;
                }
                insertLedger(walletId, balance - 1);
                return 1;
            });
            if (result != null && result >= 0) {
                return result == 1;
            }
            retries.incrementAndGet();
            backoff(attempt);
        }
        throw new IllegalStateException("retry limit");
    }

    private Boolean atomic(long walletId) {
        int updated = jdbcTemplate.update(
                "update wallets set paid_balance = paid_balance - 1, updated_at = ? where id = ? and paid_balance >= 1",
                now(), walletId);
        if (updated == 0) {
            return false;
        }
        long after = jdbcTemplate.queryForObject("select paid_balance from wallets where id = ?", Long.class,
                walletId);
        insertLedger(walletId, after);
        return true;
    }

    private void insertLedger(long walletId, long paidAfter) {
        jdbcTemplate.update("""
                insert into wallet_ledger_entries (wallet_id, kind, paid_delta, bonus_delta, paid_balance_after,
                    bonus_balance_after, created_at)
                values (?, 'UNLOCK_SLOT', -1, 0, ?, 0, ?)
                """, walletId, paidAfter, now());
    }

    private static void backoff(int attempt) {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextInt(1, 3 + attempt));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(TimeConfig.BUSINESS_ZONE);
    }

    private static Run median(List<Run> runs) {
        List<Run> sorted = runs.stream().sorted(Comparator.comparingLong(Run::elapsedMillis)).toList();
        return sorted.get(sorted.size() / 2);
    }

    private static String row(Run run, int rounds) {
        return "| " + run.strategy().label + " | " + run.scenario() + " | " + run.success() + " | " + run.rejected()
                + " | " + run.retries() + " | " + run.failures() + " | " + run.elapsedMillis() + " (" + rounds
                + "회 중) | " + String.format("%.0f", run.throughput()) + " | " + run.finalBalance() + " | "
                + run.ledgerRows() + " | " + (run.consistent() ? "일치" : "불일치") + " |";
    }

    private static int rounds() {
        String value = System.getenv("LOCK_BENCHMARK_ROUNDS");
        return value == null || value.isBlank() ? 1 : Integer.parseInt(value);
    }
}
