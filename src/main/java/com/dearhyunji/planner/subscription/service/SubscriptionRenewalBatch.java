package com.dearhyunji.planner.subscription.service;

import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.dearhyunji.planner.subscription.domain.SubscriptionStatus;
import com.dearhyunji.planner.subscription.repository.PlannerSubscriptionRepository;

/**
 * 기간이 끝난 체험·구독을 정리한다.
 * - 체험 + 자동 전환 켬, 프리미엄 ACTIVE → 프리미엄 다음 기간으로 갱신 (MVP는 결제 실패 없음, F-SUB-05에서 처리)
 * - 체험 + 자동 전환 끔, 프리미엄 CANCELED → EXPIRED (요금제 BASIC)
 * 행마다 따로 잠그고 커밋해 한 행의 실패가 다른 행 처리를 되돌리지 않게 한다.
 */
@Service
public class SubscriptionRenewalBatch {

    static final int BATCH_SIZE = 500;
    private static final List<SubscriptionStatus> DUE_STATUSES =
            List.of(SubscriptionStatus.TRIAL, SubscriptionStatus.ACTIVE, SubscriptionStatus.CANCELED);
    private static final Logger log = LoggerFactory.getLogger(SubscriptionRenewalBatch.class);

    private final PlannerSubscriptionRepository repository;
    private final TransactionTemplate readTransaction;
    private final TransactionTemplate writeTransaction;

    public SubscriptionRenewalBatch(PlannerSubscriptionRepository repository,
            PlatformTransactionManager transactionManager) {
        this.repository = repository;
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setReadOnly(true);
        this.writeTransaction = new TransactionTemplate(transactionManager);
    }

    public Result run(LocalDateTime now) {
        List<Long> dueIds = readTransaction.execute(
                status -> repository.findDueIds(DUE_STATUSES, now, PageRequest.of(0, BATCH_SIZE)));
        int renewed = 0;
        int expired = 0;
        int failed = 0;
        for (Long id : dueIds) {
            try {
                SubscriptionStatus settled = writeTransaction.execute(status -> repository.findForUpdateById(id)
                        .filter(subscription -> subscription.settle(now))
                        .map(subscription -> subscription.getStatus())
                        .orElse(null));
                if (settled == SubscriptionStatus.EXPIRED) {
                    expired++;
                } else if (settled != null) {
                    renewed++;
                }
            } catch (RuntimeException exception) {
                failed++;
                log.warn("subscription settle failed id={}", id, exception);
            }
        }
        return new Result(renewed, expired, failed);
    }

    public record Result(int renewed, int expired, int failed) {

        public boolean changed() {
            return renewed + expired + failed > 0;
        }
    }
}
