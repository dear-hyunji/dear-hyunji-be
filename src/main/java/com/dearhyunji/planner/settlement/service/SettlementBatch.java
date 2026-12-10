package com.dearhyunji.planner.settlement.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.dearhyunji.guest.proposal.service.port.SettlementSourceEntry;
import com.dearhyunji.guest.proposal.service.port.SettlementSourcePage;
import com.dearhyunji.guest.proposal.service.port.SettlementSourceReader;
import com.dearhyunji.planner.profile.service.port.PlannerProfileReader;
import com.dearhyunji.planner.settlement.domain.SettlementEntry;
import com.dearhyunji.planner.settlement.domain.SettlementRun;
import com.dearhyunji.planner.settlement.repository.SettlementEntryRepository;
import com.dearhyunji.planner.settlement.repository.SettlementRunRepository;

/**
 * 끝난 날짜의 열람·되돌림 원천을 Unlock Port로 읽어 정산 행으로 저장한다.
 * - 오늘은 정산하지 않는다(그날 되돌림이 더 생길 수 있다).
 * - 최근 LOOKBACK_DAYS일을 매번 다시 읽고, 그 앞이라도 완료 기록(settlement_runs)이 없는 날부터 따라잡는다.
 *   이미 정산한 원천은 source_entry_id로 걸러 한 번만 저장한다(UNIQUE가 최종 보장).
 * - 플래너·날짜마다 따로 커밋해 한 플래너의 실패가 다른 플래너 정산을 되돌리지 않게 한다.
 */
@Service
public class SettlementBatch {

    static final int LOOKBACK_DAYS = 3;
    static final int MAX_CATCH_UP_DAYS = 31;
    static final int PLANNER_PAGE_SIZE = 500;
    static final int SOURCE_PAGE_SIZE = 500;
    private static final Logger log = LoggerFactory.getLogger(SettlementBatch.class);

    private final SettlementSourceReader sourceReader;
    private final PlannerProfileReader plannerProfileReader;
    private final SettlementEntryRepository repository;
    private final SettlementRunRepository runRepository;
    private final TransactionTemplate readTransaction;
    private final TransactionTemplate writeTransaction;

    public SettlementBatch(SettlementSourceReader sourceReader,
            PlannerProfileReader plannerProfileReader,
            SettlementEntryRepository repository,
            SettlementRunRepository runRepository,
            PlatformTransactionManager transactionManager) {
        this.sourceReader = sourceReader;
        this.plannerProfileReader = plannerProfileReader;
        this.repository = repository;
        this.runRepository = runRepository;
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setReadOnly(true);
        this.writeTransaction = new TransactionTemplate(transactionManager);
    }

    /**
     * @param today Asia/Seoul 기준 오늘. 최근 LOOKBACK_DAYS일과, 그보다 앞이라도 아직 완료 기록이 없는 날
     *              (최대 MAX_CATCH_UP_DAYS일 전까지)부터 어제까지 정산한다. 배치가 며칠 멈췄어도 다음 실행이 따라잡는다.
     */
    public Result run(LocalDate today, LocalDateTime now) {
        LocalDate yesterday = today.minusDays(1);
        LocalDate floor = today.minusDays(MAX_CATCH_UP_DAYS);
        Set<LocalDate> completed = new HashSet<>(readTransaction.execute(
                status -> runRepository.findCompletedDates(floor, yesterday)));
        LocalDate from = today.minusDays(LOOKBACK_DAYS);
        for (LocalDate date = floor; date.isBefore(from); date = date.plusDays(1)) {
            if (!completed.contains(date)) {
                from = date;
                break;
            }
        }
        Result result = settleDates(from, yesterday, now);
        if (result.incompleteDates().contains(floor)) {
            // 다음 실행부터는 자동 범위(MAX_CATCH_UP_DAYS일)를 벗어나 다시 시도하지 않는다. 운영자가 settleDates로 직접 다시 돌려야 한다.
            log.error("settlement date left catch-up window without completing date={}", floor);
        }
        return result;
    }

    /**
     * from~to(포함)를 날짜마다 모든 플래너에 대해 정산한다. 날짜 하나가 실패 없이 끝나면 완료로 기록한다.
     * 이미 정산한 원천은 건너뛰므로 같은 날짜를 다시 돌려도 안전하다(운영 중 특정 날짜 재실행에도 쓴다).
     */
    public Result settleDates(LocalDate from, LocalDate to, LocalDateTime now) {
        int created = 0;
        int failed = 0;
        List<LocalDate> incompleteDates = new ArrayList<>();
        for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
            LocalDate settlementDate = date;
            int failedBefore = failed;
            long afterId = 0;
            List<Long> plannerIds;
            do {
                plannerIds = plannerProfileReader.findPlannerIdsAfter(afterId, PLANNER_PAGE_SIZE);
                for (long plannerId : plannerIds) {
                    try {
                        Integer saved = writeTransaction.execute(status -> settle(plannerId, settlementDate, now));
                        created += saved == null ? 0 : saved;
                    } catch (RuntimeException exception) {
                        failed++;
                        log.warn("settlement failed plannerId={} date={}", plannerId, settlementDate, exception);
                    }
                }
                afterId = plannerIds.isEmpty() ? afterId : plannerIds.getLast();
            } while (plannerIds.size() == PLANNER_PAGE_SIZE);
            if (failed != failedBefore || !markCompleted(settlementDate, now)) {
                incompleteDates.add(settlementDate);
            }
        }
        return new Result(created, failed, List.copyOf(incompleteDates));
    }

    /**
     * 완료 기록에 실패해도 다음 날짜 정산은 이어간다. 서버 두 대가 같은 날짜를 동시에 기록해 PK가 겹친 경우라면
     * 이미 다른 쪽이 완료로 남겼고, 다른 이유라면 다음 실행이 그 날짜부터 다시 정산한다(이미 정산한 원천은 건너뛴다).
     */
    private boolean markCompleted(LocalDate date, LocalDateTime now) {
        try {
            writeTransaction.executeWithoutResult(status -> saveCompleted(date, now));
            return true;
        } catch (RuntimeException exception) {
            log.warn("settlement run record failed date={}", date, exception);
            return false;
        }
    }

    private void saveCompleted(LocalDate date, LocalDateTime now) {
        runRepository.findById(date).ifPresentOrElse(
                run -> run.completeAgain(now),
                () -> runRepository.save(SettlementRun.completed(date, now)));
    }

    /** 한 플래너의 하루 원천을 끝까지 읽어 아직 정산하지 않은 것만 저장한다. 저장한 건수를 돌려준다. */
    int settle(long plannerId, LocalDate date, LocalDateTime now) {
        int saved = 0;
        String cursor = null;
        do {
            SettlementSourcePage page = sourceReader.getSettlementSourceEntries(plannerId, date, cursor,
                    SOURCE_PAGE_SIZE);
            List<SettlementSourceEntry> items = page.items();
            if (!items.isEmpty()) {
                Set<Long> settled = new HashSet<>(repository.findSettledSourceIds(
                        items.stream().map(SettlementSourceEntry::sourceEntryId).toList()));
                List<SettlementEntry> entries = items.stream()
                        .filter(item -> !settled.contains(item.sourceEntryId()))
                        .map(item -> SettlementEntry.settle(plannerId, date, item, now))
                        .toList();
                repository.saveAll(entries);
                saved += entries.size();
            }
            cursor = page.nextCursor();
        } while (cursor != null);
        return saved;
    }

    /** @param incompleteDates 실패가 있었거나 완료 기록을 남기지 못해 다음 실행이 다시 정산할 날짜 */
    public record Result(int created, int failed, List<LocalDate> incompleteDates) {

        public boolean changed() {
            return created + failed > 0;
        }
    }
}
