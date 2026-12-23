package com.dearhyunji.guest.myplan.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * AI가 순서를 짠 동선 최적화 한 번. 일정(의뢰서)당 {@value #FREE_USES}번까지 무료, 그 뒤로는 1번에 {@value #PAID_STAMPS}도장.
 * 같은 Idempotency-Key로 다시 오면 저장한 응답을 그대로 돌려주고 다시 차감하지 않는다.
 * 세지 않는 응답(AI를 못 쓴 정렬·같은 순서·캐시·칸 2개 미만)도 같은 키 재요청을 위해 counted=false로 남긴다.
 */
@Entity
@Table(name = "my_plan_optimize_uses")
public class MyPlanOptimizeUse {

    public static final int FREE_USES = 3;
    public static final int PAID_STAMPS = 1;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "guest_profile_id", nullable = false, updatable = false)
    private Long guestProfileId;

    @Column(name = "trip_request_id", nullable = false, updatable = false)
    private Long tripRequestId;

    @Column(name = "idempotency_key", nullable = false, updatable = false, length = 100)
    private String idempotencyKey;

    @Column(name = "request_hash", nullable = false, updatable = false, length = 64)
    private String requestHash;

    @Column(name = "stamps", nullable = false, updatable = false)
    private int stamps;

    @Column(name = "ledger_entry_id", updatable = false)
    private Long ledgerEntryId;

    /** 무료 횟수에 세는지. AI가 순서를 바꿔 짠 경우만 true다. */
    @Column(name = "counted", nullable = false, updatable = false)
    private boolean counted;

    @Column(name = "response_json", nullable = false, updatable = false, columnDefinition = "TEXT")
    private String responseJson;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected MyPlanOptimizeUse() {
    }

    public static MyPlanOptimizeUse of(long guestProfileId, long tripRequestId, String idempotencyKey,
            String requestHash, int stamps, Long ledgerEntryId, String responseJson, LocalDateTime now) {
        MyPlanOptimizeUse use = new MyPlanOptimizeUse();
        use.guestProfileId = guestProfileId;
        use.tripRequestId = tripRequestId;
        use.idempotencyKey = idempotencyKey;
        use.requestHash = requestHash;
        use.stamps = stamps;
        use.ledgerEntryId = ledgerEntryId;
        use.counted = true;
        use.responseJson = responseJson;
        use.createdAt = now;
        return use;
    }

    /** 세지 않는 응답. 같은 키 재요청에 그대로 돌려주려고만 남긴다. */
    public static MyPlanOptimizeUse uncounted(long guestProfileId, long tripRequestId, String idempotencyKey,
            String requestHash, String responseJson, LocalDateTime now) {
        MyPlanOptimizeUse use = of(guestProfileId, tripRequestId, idempotencyKey, requestHash, 0, null, responseJson,
                now);
        use.counted = false;
        return use;
    }

    /** 이미 쓴 횟수로 이번 한 번에 낼 도장. */
    public static int stampsFor(long usedBefore) {
        return usedBefore < FREE_USES ? 0 : PAID_STAMPS;
    }

    public static int freeLeft(long used) {
        return (int) Math.max(0, FREE_USES - used);
    }

    public boolean matchesRequest(String hash) {
        return requestHash.equals(hash);
    }

    public Long getId() {
        return id;
    }

    public int getStamps() {
        return stamps;
    }

    public String getResponseJson() {
        return responseJson;
    }
}
