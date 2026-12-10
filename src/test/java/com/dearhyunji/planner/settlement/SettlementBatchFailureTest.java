package com.dearhyunji.planner.settlement;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.proposal.service.port.SettlementSourceReader;
import com.dearhyunji.planner.settlement.domain.SettlementRun;
import com.dearhyunji.planner.settlement.repository.SettlementRunRepository;
import com.dearhyunji.planner.settlement.service.SettlementBatch;
import com.dearhyunji.support.GuestFixture;

/**
 * 정산이 실패하거나 완료 기록이 충돌해도 다른 날짜 정산이 멈추지 않는지 본다.
 * 다른 테스트의 완료 기록과 겹치지 않게 아주 먼 과거 날짜를 쓴다.
 */
@ActiveProfiles("test")
@SpringBootTest
@ExtendWith(OutputCaptureExtension.class)
class SettlementBatchFailureTest {

    @MockitoSpyBean
    SettlementSourceReader sourceReader;

    @MockitoSpyBean
    SettlementRunRepository runRepository;

    @Autowired
    SettlementBatch batch;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void 한_플래너가_실패한_날짜는_완료로_남기지_않고_다음_날짜는_이어서_정산한다() {
        LocalDate failedDay = LocalDate.of(2001, 3, 1);
        LocalDate nextDay = failedDay.plusDays(1);
        long plannerId = planner();
        doThrow(new IllegalStateException("원천 조회 실패"))
                .when(sourceReader).getSettlementSourceEntries(eq(plannerId), eq(failedDay), isNull(), anyInt());

        SettlementBatch.Result result = batch.settleDates(failedDay, nextDay, now());

        assertThat(result.failed()).isOne();
        assertThat(result.incompleteDates()).containsExactly(failedDay);
        assertThat(runRepository.existsById(failedDay)).isFalse();
        assertThat(runRepository.existsById(nextDay)).isTrue();
    }

    @Test
    void 완료_기록이_충돌해도_뒤_날짜_정산과_기록은_멈추지_않는다() {
        LocalDate conflictDay = LocalDate.of(2002, 3, 1);
        LocalDate nextDay = conflictDay.plusDays(1);
        // 다른 서버가 같은 날짜를 먼저 기록해 PK가 겹친 상황
        doThrow(new DataIntegrityViolationException("duplicate settlement_date"))
                .when(runRepository).save(argThat((SettlementRun run) -> conflictDay.equals(run.settlementDate())));

        SettlementBatch.Result result = batch.settleDates(conflictDay, nextDay, now());

        assertThat(result.failed()).isZero();
        assertThat(result.incompleteDates()).containsExactly(conflictDay);
        assertThat(runRepository.existsById(nextDay)).isTrue();
    }

    @Test
    void 자동_범위의_마지막_날까지_실패하면_범위에서_빠진다고_에러_로그를_남긴다(CapturedOutput output) {
        LocalDate today = LocalDate.of(2003, 3, 1);
        LocalDate lastChance = today.minusDays(31);
        long plannerId = planner();
        doThrow(new IllegalStateException("원천 조회 실패"))
                .when(sourceReader).getSettlementSourceEntries(eq(plannerId), eq(lastChance), isNull(), anyInt());

        SettlementBatch.Result result = batch.run(today, now());

        assertThat(result.incompleteDates()).containsExactly(lastChance);
        assertThat(output).contains("settlement date left catch-up window without completing date=" + lastChance);
    }

    private long planner() {
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.NAVER,
                "settlement-failure-" + UUID.randomUUID());
        LocalDateTime now = now();
        jdbcTemplate.update("insert into planner_profiles "
                        + "(account_id, region_id, onboarded_at, region_changed_at, created_at, updated_at) "
                        + "values (?, ?, ?, ?, ?, ?)",
                accountId, guestFixture.travelZoneId(), now, now, now, now);
        return jdbcTemplate.queryForObject("select id from planner_profiles where account_id = ?", Long.class,
                accountId);
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(TimeConfig.BUSINESS_ZONE);
    }
}
