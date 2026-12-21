package com.dearhyunji.planner.subscription.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.auth.service.port.TrialSubjectReader;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.planner.subscription.domain.PlanType;
import com.dearhyunji.planner.subscription.domain.PlannerSubscription;
import com.dearhyunji.planner.subscription.domain.SubscriptionErrorCode;
import com.dearhyunji.planner.subscription.domain.SubscriptionProduct;
import com.dearhyunji.planner.subscription.domain.SubscriptionStatus;
import com.dearhyunji.planner.subscription.domain.TrialUsage;
import com.dearhyunji.planner.subscription.repository.PlannerSubscriptionRepository;
import com.dearhyunji.planner.subscription.repository.SubscriptionProductRepository;
import com.dearhyunji.planner.subscription.repository.TrialUsageRepository;
import com.dearhyunji.planner.subscription.service.port.PlanSnapshot;
import com.dearhyunji.planner.subscription.service.port.SubscriptionSnapshot;
import com.dearhyunji.planner.subscription.service.port.SubscriptionSnapshotReader;

@Service
public class SubscriptionService implements SubscriptionSnapshotReader {

    private final PlannerSubscriptionRepository subscriptionRepository;
    private final TrialUsageRepository trialUsageRepository;
    private final SubscriptionProductRepository productRepository;
    private final TrialSubjectReader trialSubjectReader;
    private final Clock clock;

    public SubscriptionService(PlannerSubscriptionRepository subscriptionRepository,
            TrialUsageRepository trialUsageRepository,
            SubscriptionProductRepository productRepository,
            TrialSubjectReader trialSubjectReader,
            Clock clock) {
        this.subscriptionRepository = subscriptionRepository;
        this.trialUsageRepository = trialUsageRepository;
        this.productRepository = productRepository;
        this.trialSubjectReader = trialSubjectReader;
        this.clock = clock;
    }

    @Transactional
    public SubscriptionSnapshot startTrial(long plannerId, long accountId) {
        String subjectKey = trialSubjectReader.getTrialSubjectKey(accountId);
        if (trialUsageRepository.existsById(subjectKey)) {
            throw new ApiException(SubscriptionErrorCode.TRIAL_ALREADY_USED);
        }
        LocalDateTime now = now();
        try {
            trialUsageRepository.saveAndFlush(TrialUsage.record(subjectKey, now));
            subscriptionRepository.saveAndFlush(PlannerSubscription.startTrial(plannerId, now));
        } catch (DataIntegrityViolationException duplicated) {
            throw new ApiException(SubscriptionErrorCode.TRIAL_ALREADY_USED);
        }
        return getSnapshot(plannerId, accountId);
    }

    /**
     * 프리미엄 결제. MVP는 실제 PG 결제 없이 seed 상품으로 바로 시작한다(open-questions: 실결제는 별도 ADR).
     * 체험 중이면 남은 체험 기간을 버리고 결제 시각부터 새 기간을 시작한다.
     */
    @Transactional
    public void startPremium(long plannerId) {
        requirePremiumProduct();
        LocalDateTime now = now();
        Optional<PlannerSubscription> existing = subscriptionRepository.findForUpdateByPlannerId(plannerId);
        if (existing.isPresent()) {
            PlannerSubscription subscription = existing.get();
            if (subscription.isPremiumInProgress(now)) {
                throw new ApiException(SubscriptionErrorCode.ALREADY_PREMIUM);
            }
            subscription.upgradeToPremium(now);
            return;
        }
        try {
            subscriptionRepository.saveAndFlush(PlannerSubscription.startPremium(plannerId, now));
        } catch (DataIntegrityViolationException | PessimisticLockingFailureException concurrentStart) {
            // 같은 플래너의 동시 결제: uk_planner_subscriptions_planner(H2) 또는 InnoDB 갭 잠금 교착(MySQL)으로
            // 한쪽만 성공한다. 진 쪽은 이미 다른 요청이 시작했으므로 중복 결제로 응답한다.
            throw new ApiException(SubscriptionErrorCode.ALREADY_PREMIUM);
        }
    }

    @Transactional
    public void changeAutoRenew(long plannerId, boolean autoRenew) {
        LocalDateTime now = now();
        PlannerSubscription subscription = subscriptionRepository.findForUpdateByPlannerId(plannerId)
                .filter(found -> found.isCurrent(now))
                .orElseThrow(() -> new ApiException(SubscriptionErrorCode.SUBSCRIPTION_NOT_IN_PROGRESS));
        subscription.changeAutoRenew(autoRenew, now);
    }

    @Override
    @Transactional(readOnly = true)
    public PlanSnapshot getSubscriptionSnapshot(long plannerId) {
        LocalDateTime now = now();
        return subscriptionRepository.findByPlannerId(plannerId)
                .map(subscription -> subscription.isCurrent(now)
                        ? new PlanSnapshot(
                                subscription.getPlanType(),
                                subscription.getStatus(),
                                subscription.getPeriodEndAt(),
                                subscription.getPlanType().feeRateBps())
                        : basic(SubscriptionStatus.EXPIRED))
                .orElseGet(() -> basic(null));
    }

    @Transactional(readOnly = true)
    public SubscriptionSnapshot getSnapshot(Long plannerId, long accountId) {
        String subjectKey = trialSubjectReader.getTrialSubjectKey(accountId);
        boolean trialUsed = trialUsageRepository.existsById(subjectKey);
        Long premiumMonthlyWon = productRepository.findById(PlanType.PREMIUM)
                .filter(SubscriptionProduct::isActive)
                .map(SubscriptionProduct::getMonthlyPriceWon)
                .orElse(null);
        if (plannerId == null) {
            return new SubscriptionSnapshot(PlanType.BASIC, null, trialUsed, null, null, null, false, premiumMonthlyWon);
        }
        LocalDateTime now = now();
        return subscriptionRepository.findByPlannerId(plannerId)
                .filter(subscription -> subscription.isCurrent(now))
                .map(subscription -> {
                    boolean trial = subscription.getPlanType() == PlanType.TRIAL;
                    boolean premium = subscription.getPlanType() == PlanType.PREMIUM;
                    return new SubscriptionSnapshot(
                            subscription.getPlanType(),
                            subscription.getStatus(),
                            trialUsed,
                            trial ? subscription.getPeriodStartAt() : null,
                            trial ? subscription.getPeriodEndAt() : null,
                            premium ? subscription.getPeriodEndAt() : null,
                            subscription.isAutoRenew(),
                            premiumMonthlyWon);
                })
                .orElseGet(() -> new SubscriptionSnapshot(
                        PlanType.BASIC, null, trialUsed, null, null, null, false, premiumMonthlyWon));
    }

    private void requirePremiumProduct() {
        productRepository.findById(PlanType.PREMIUM)
                .filter(SubscriptionProduct::isActive)
                .orElseThrow(() -> new ApiException(SubscriptionErrorCode.PREMIUM_PRODUCT_UNAVAILABLE));
    }

    private static PlanSnapshot basic(SubscriptionStatus status) {
        return new PlanSnapshot(PlanType.BASIC, status, null, PlanType.BASIC.feeRateBps());
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }
}
