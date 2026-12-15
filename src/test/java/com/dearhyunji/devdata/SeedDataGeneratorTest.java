package com.dearhyunji.devdata;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles("test")
@SpringBootTest
class SeedDataGeneratorTest {

    @Autowired
    SeedDataGenerator generator;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void 실제_서비스로_데이터를_만들고_두_번째는_건너뛰며_잔액은_원장_합계와_같다() {
        SeedOptions options = new SeedOptions("t1-", 6, 6, 2, 2, 7L);

        SeedResult first = generator.generate(options);

        assertThat(first.skipped()).isFalse();
        assertThat(first.tripRequests()).isEqualTo(12);
        assertThat(first.payments()).isGreaterThanOrEqualTo(6);
        assertThat(first.proposals()).isPositive();
        assertThat(first.unlocks()).isPositive();
        assertThat(generator.generate(options).skipped()).isTrue();
        Long mismatched = jdbcTemplate.queryForObject("""
                select count(*) from wallets w
                where w.paid_balance <> (select coalesce(sum(e.paid_delta), 0) from wallet_ledger_entries e
                                         where e.wallet_id = w.id)
                   or w.bonus_balance <> (select coalesce(sum(e.bonus_delta), 0) from wallet_ledger_entries e
                                          where e.wallet_id = w.id)
                """, Long.class);
        assertThat(mismatched).isZero();
    }
}
