package com.dearhyunji.devdata;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.dearhyunji.planner.proposal.domain.DraftContent;
import com.dearhyunji.planner.proposal.service.ProposalCommandService;
import com.dearhyunji.planner.proposal.service.draft.DraftContentCodec;

@ActiveProfiles("test")
@SpringBootTest
class SeedDataGeneratorTest {

    @Autowired
    SeedDataGenerator generator;

    @Autowired
    DraftContentCodec draftContentCodec;

    @Autowired
    ProposalCommandService proposalCommandService;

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
        assertSeedDraftsMatchSubmittedSlots();
    }

    private void assertSeedDraftsMatchSubmittedSlots() {
        jdbcTemplate.query("""
                select p.id, p.planner_id, p.trip_request_id, p.full_price, p.draft_content from proposals p
                join planner_profiles pp on pp.id = p.planner_id
                join oauth_identities o on o.account_id = pp.account_id
                where o.provider_id like 'mock:t1-%'
                """, rs -> {
            long proposalId = rs.getLong("id");
            DraftContent draft = draftContentCodec.read(rs.getString("draft_content"));
            assertThat(draft.fullPrice()).isEqualTo(rs.getInt("full_price"));
            assertThat(proposalCommandService.getDraft(rs.getLong("planner_id"), rs.getLong("trip_request_id")))
                    .isNotNull();
            assertThat(draft.allItems()).hasSize(jdbcTemplate.queryForObject(
                    "select count(*) from proposal_slots where proposal_id = ?", Integer.class, proposalId));
            for (DraftContent.Day day : draft.days()) {
                assertThat(jdbcTemplate.queryForList(
                        "select distinct visit_date from proposal_slots where proposal_id = ? and day_no = ?",
                        LocalDate.class, proposalId, day.day())).containsExactly(day.date());
            }
        });
    }
}
