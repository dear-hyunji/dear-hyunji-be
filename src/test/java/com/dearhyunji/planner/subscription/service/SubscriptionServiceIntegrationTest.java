package com.dearhyunji.planner.subscription.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.planner.profile.service.PlannerProfileService;
import com.dearhyunji.planner.subscription.domain.PlanType;
import com.dearhyunji.planner.subscription.domain.PlannerSubscription;
import com.dearhyunji.planner.subscription.domain.SubscriptionErrorCode;
import com.dearhyunji.planner.subscription.domain.SubscriptionStatus;
import com.dearhyunji.planner.subscription.repository.PlannerSubscriptionRepository;
import com.dearhyunji.planner.subscription.service.port.PlanSnapshot;
import com.dearhyunji.region.dto.RegionGroupResponse;
import com.dearhyunji.region.service.RegionQueryService;

@ActiveProfiles("test")
@SpringBootTest
class SubscriptionServiceIntegrationTest {

    @Autowired
    SubscriptionService subscriptionService;

    @Autowired
    SubscriptionRenewalBatch renewalBatch;

    @Autowired
    PlannerSubscriptionRepository repository;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    PlannerProfileService plannerProfileService;

    @Autowired
    RegionQueryService regionQueryService;

    @Test
    void basicPlannerStartsPremiumOnceAndSnapshotReportsZeroFee() {
        long plannerId = plannerId();
        assertThat(subscriptionService.getSubscriptionSnapshot(plannerId))
                .isEqualTo(new PlanSnapshot(PlanType.BASIC, null, null, 5_000));

        subscriptionService.startPremium(plannerId);

        PlanSnapshot snapshot = subscriptionService.getSubscriptionSnapshot(plannerId);
        assertThat(snapshot.plan()).isEqualTo(PlanType.PREMIUM);
        assertThat(snapshot.status()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(snapshot.periodEndAt()).isNotNull();
        assertThat(snapshot.feeRateBps()).isZero();
        expectError(() -> subscriptionService.startPremium(plannerId), SubscriptionErrorCode.ALREADY_PREMIUM);
    }

    @Test
    void canceledPremiumKeepsPremiumUntilPeriodEndAndCanBeResumed() {
        long plannerId = plannerId();
        subscriptionService.startPremium(plannerId);

        subscriptionService.changeAutoRenew(plannerId, false);
        PlanSnapshot canceled = subscriptionService.getSubscriptionSnapshot(plannerId);
        assertThat(canceled.plan()).isEqualTo(PlanType.PREMIUM);
        assertThat(canceled.status()).isEqualTo(SubscriptionStatus.CANCELED);
        assertThat(canceled.feeRateBps()).isZero();
        expectError(() -> subscriptionService.startPremium(plannerId), SubscriptionErrorCode.ALREADY_PREMIUM);

        subscriptionService.changeAutoRenew(plannerId, true);
        assertThat(subscriptionService.getSubscriptionSnapshot(plannerId).status())
                .isEqualTo(SubscriptionStatus.ACTIVE);
    }

    @Test
    void endedTrialCountsAsBasicBeforeBatchAndCanBuyPremium() {
        long plannerId = plannerId();
        repository.saveAndFlush(PlannerSubscription.startTrial(plannerId, LocalDateTime.now().minusDays(31)));

        assertThat(subscriptionService.getSubscriptionSnapshot(plannerId))
                .isEqualTo(new PlanSnapshot(PlanType.BASIC, SubscriptionStatus.EXPIRED, null, 5_000));
        expectError(() -> subscriptionService.changeAutoRenew(plannerId, true),
                SubscriptionErrorCode.SUBSCRIPTION_NOT_IN_PROGRESS);

        subscriptionService.startPremium(plannerId);

        assertThat(subscriptionService.getSubscriptionSnapshot(plannerId).plan()).isEqualTo(PlanType.PREMIUM);
    }

    @Test
    void plannerWithoutSubscriptionCannotChangeAutoRenew() {
        long plannerId = plannerId();

        expectError(() -> subscriptionService.changeAutoRenew(plannerId, false),
                SubscriptionErrorCode.SUBSCRIPTION_NOT_IN_PROGRESS);
    }

    @Test
    void batchExpiresOrRenewsOnlyEndedSubscriptions() {
        LocalDateTime now = LocalDateTime.of(2030, 6, 1, 12, 0);
        long expiringTrial = saved(PlannerSubscription.startTrial(plannerId(), now.minusDays(30)));
        PlannerSubscription autoTrial = PlannerSubscription.startTrial(plannerId(), now.minusDays(31));
        autoTrial.changeAutoRenew(true, now.minusDays(30));
        long convertingTrial = saved(autoTrial);
        PlannerSubscription canceledPremium = PlannerSubscription.startPremium(plannerId(), now.minusMonths(1));
        canceledPremium.changeAutoRenew(false, now.minusDays(10));
        long canceled = saved(canceledPremium);
        long runningTrial = saved(PlannerSubscription.startTrial(plannerId(), now.minusDays(29)));

        SubscriptionRenewalBatch.Result result = renewalBatch.run(now);

        assertThat(result.expired()).isGreaterThanOrEqualTo(2);
        assertThat(result.renewed()).isGreaterThanOrEqualTo(1);
        assertThat(repository.findById(expiringTrial).orElseThrow().getStatus()).isEqualTo(SubscriptionStatus.EXPIRED);
        PlannerSubscription converted = repository.findById(convertingTrial).orElseThrow();
        assertThat(converted.getPlanType()).isEqualTo(PlanType.PREMIUM);
        assertThat(converted.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(converted.getPeriodStartAt()).isEqualTo(now.minusDays(1));
        assertThat(repository.findById(canceled).orElseThrow().getStatus()).isEqualTo(SubscriptionStatus.EXPIRED);
        assertThat(repository.findById(runningTrial).orElseThrow().getStatus()).isEqualTo(SubscriptionStatus.TRIAL);
    }

    @Test
    void concurrentPremiumStartsCreateOnlyOneSubscription() throws Exception {
        long plannerId = plannerId();
        int attempts = 4;
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger duplicated = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(attempts);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < attempts; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    try {
                        subscriptionService.startPremium(plannerId);
                        succeeded.incrementAndGet();
                    } catch (ApiException exception) {
                        assertThat(exception.errorCode()).isEqualTo(SubscriptionErrorCode.ALREADY_PREMIUM);
                        duplicated.incrementAndGet();
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get();
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(succeeded.get()).isOne();
        assertThat(duplicated.get()).isEqualTo(attempts - 1);
        assertThat(repository.findByPlannerId(plannerId)).isPresent();
    }

    private long saved(PlannerSubscription subscription) {
        return repository.saveAndFlush(subscription).getId();
    }

    private long plannerId() {
        long accountId = accountLinkService.findOrCreateAccount(
                AuthProvider.GOOGLE, "subscription-service-" + UUID.randomUUID());
        RegionGroupResponse group = regionQueryService.getActiveRegionTree().getFirst();
        long regionId = Long.parseLong(group.travelZones().getFirst().id());
        return plannerProfileService.onboard(accountId, regionId).plannerId();
    }

    private static void expectError(Runnable call, SubscriptionErrorCode errorCode) {
        assertThatThrownBy(call::run)
                .isInstanceOf(ApiException.class)
                .satisfies(exception -> assertThat(((ApiException) exception).errorCode()).isEqualTo(errorCode));
    }
}
