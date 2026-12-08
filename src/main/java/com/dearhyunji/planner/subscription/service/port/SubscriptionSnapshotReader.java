package com.dearhyunji.planner.subscription.service.port;

/**
 * Unlock(조석래)·Proposal이 플래너의 현재 요금제를 읽는 Port.
 * Unlock은 열람 트랜잭션에서 이 값을 스냅샷으로 저장하고 boolean 하나로 축약하지 않는다.
 */
public interface SubscriptionSnapshotReader {

    PlanSnapshot getSubscriptionSnapshot(long plannerId);
}
