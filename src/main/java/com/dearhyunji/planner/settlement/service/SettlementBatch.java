package com.dearhyunji.planner.settlement.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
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
import com.dearhyunji.planner.settlement.repository.SettlementEntryRepository;

/**
 * 끝난 날짜의 열람·되돌림 원천을 Unlock Port로 읽어 정산 행으로 저장한다.
 * - 오늘은 정산하지 않는다(그날 되돌림이 더 생길 수 있다).
 * - 최근 LOOKBACK_DAYS일을 매번 다시 읽는다. 배치가 하루 빠져도 다음 실행이 채우고, 이미 정산한 원천은
 *   source_entry_id로 걸러 한 번만 저장한다(UNIQUE가 최종 보장).
 * - 플래너·날짜마다 따로 커밋해 한 플래너의 실패가 다른 플래너 정산을 되돌리지 않게 한다.
 */
@Service
public class SettlementBatch {

    static final int LOOKBACK_DAYS = 3;
    static final int PLANNER_PAGE_SIZE = 500;
    static final int SOURCE_PAGE_SIZE = 500;
    private static final Logger log = LoggerFactory.getLogger(SettlementBatch.class);

    private final SettlementSourceReader sourceReader;
    private final PlannerProfileReader plannerProfileReader;
    private final SettlementEntryRepository repository;
    private final TransactionTemplate writeTransaction;

    public SettlementBatch(SettlementSourceReader sourceReader,
            PlannerProfileReader plannerProfileReader,
            SettlementEntryRepository repository,
            PlatformTransactionManager transactionManager) {
        this.sourceReader = sourceReader;
        this.plannerProfileReader = plannerProfileReader;
        this.repository = repository;
        this.writeTransaction = new TransactionTemplate(transactionManager);
    }

    /** @param today Asia/Seoul 기준 오늘. 어제부터 LOOKBACK_DAYS일 전까지 정산한다. */
    public Result run(LocalDate today, LocalDateTime now) {
        int created = 0;
        int failed = 0;
        for (int daysAgo = LOOKBACK_DAYS; daysAgo >= 1; daysAgo--) {
            LocalDate date = today.minusDays(daysAgo);
            long afterId = 0;
            List<Long> plannerIds;
            do {
                plannerIds = plannerProfileReader.findPlannerIdsAfter(afterId, PLANNER_PAGE_SIZE);
                for (long plannerId : plannerIds) {
                    try {
                        Integer saved = writeTransaction.execute(status -> settle(plannerId, date, now));
                        created += saved == null ? 0 : saved;
                    } catch (RuntimeException exception) {
                        failed++;
                        log.warn("settlement failed plannerId={} date={}", plannerId, date, exception);
                    }
                }
                afterId = plannerIds.isEmpty() ? afterId : plannerIds.getLast();
            } while (plannerIds.size() == PLANNER_PAGE_SIZE);
        }
        return new Result(created, failed);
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

    public record Result(int created, int failed) {

        public boolean changed() {
            return created + failed > 0;
        }
    }
}
