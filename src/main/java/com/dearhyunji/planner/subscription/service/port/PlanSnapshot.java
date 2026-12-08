package com.dearhyunji.planner.subscription.service.port;

import java.time.LocalDateTime;

import com.dearhyunji.planner.subscription.domain.PlanType;
import com.dearhyunji.planner.subscription.domain.SubscriptionStatus;

/**
 * 조회 시각 기준 요금제.
 * 체험·구독이 없거나 끝났으면(배치 전 포함) plan=BASIC, periodEndAt=null이고,
 * 구독 행이 아예 없으면 status=null, 끝난 행이면 status=EXPIRED다.
 * 프리미엄 CANCELED는 기간 끝까지 PREMIUM 수수료가 적용된다.
 *
 * @param feeRateBps 수수료율(1/10000). BASIC 5000(50%), TRIAL·PREMIUM 0
 */
public record PlanSnapshot(
        PlanType plan,
        SubscriptionStatus status,
        LocalDateTime periodEndAt,
        int feeRateBps
) {
}
