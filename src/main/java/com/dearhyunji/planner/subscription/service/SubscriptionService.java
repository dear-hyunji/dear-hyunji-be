package com.dearhyunji.planner.subscription.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.auth.service.port.TrialSubjectReader;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.planner.subscription.domain.PlanType;
import com.dearhyunji.planner.subscription.domain.PlannerSubscription;
import com.dearhyunji.planner.subscription.domain.SubscriptionErrorCode;
import com.dearhyunji.planner.subscription.domain.SubscriptionProduct;
import com.dearhyunji.planner.subscription.domain.TrialUsage;
import com.dearhyunji.planner.subscription.repository.PlannerSubscriptionRepository;
import com.dearhyunji.planner.subscription.repository.SubscriptionProductRepository;
import com.dearhyunji.planner.subscription.repository.TrialUsageRepository;
import com.dearhyunji.planner.subscription.service.port.SubscriptionSnapshot;

@Service
public class SubscriptionService {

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

    @Transactional(readOnly = true)
    public SubscriptionSnapshot getSnapshot(Long plannerId, long accountId) {
        String subjectKey = trialSubjectReader.getTrialSubjectKey(accountId);
        boolean trialUsed = trialUsageRepository.existsById(subjectKey);
        Long premiumMonthlyWon = productRepository.findById(PlanType.PREMIUM)
                .filter(SubscriptionProduct::isActive)
                .map(SubscriptionProduct::getMonthlyPriceWon)
                .orElse(null);
        if (plannerId == null) {
            return new SubscriptionSnapshot(PlanType.BASIC, null, trialUsed, null, null, false, premiumMonthlyWon);
        }
        return subscriptionRepository.findByPlannerId(plannerId)
                .map(subscription -> new SubscriptionSnapshot(
                        subscription.getPlanType(),
                        subscription.getStatus(),
                        trialUsed,
                        subscription.getPlanType() == PlanType.TRIAL ? subscription.getPeriodStartAt() : null,
                        subscription.getPlanType() == PlanType.TRIAL ? subscription.getPeriodEndAt() : null,
                        subscription.isAutoRenew(),
                        premiumMonthlyWon
                ))
                .orElseGet(() -> new SubscriptionSnapshot(
                        PlanType.BASIC, null, trialUsed, null, null, false, premiumMonthlyWon));
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }
}
