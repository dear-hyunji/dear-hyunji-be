package com.dearhyunji.planner.proposal.service.assist;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;

/**
 * AI 의미 검증 결과. 칸 ID별로 의뢰서 요청사항과 어긋날 수 있다고 본 칸만 담는다.
 * 미해결 충돌은 제출을 막는다. AI 확인 실패만으로는 제출을 막지 않으며 규칙 위반은 AI가 뒤집지 못한다.
 */
public record SemanticCheck(Status status, Map<String, Flag> flags, UnavailableReason unavailableReason, Instant retryAt) {

    public SemanticCheck(Status status, Map<String, Flag> flags) {
        this(status, flags, status == Status.UNAVAILABLE ? UnavailableReason.CHECK_FAILED : null, null);
    }

    public SemanticCheck {
        Objects.requireNonNull(status, "status");
        if (status == Status.UNAVAILABLE) {
            Objects.requireNonNull(unavailableReason, "UNAVAILABLE requires a reason");
        }
        flags = Map.copyOf(flags);
    }

    public static SemanticCheck noConditions() {
        return new SemanticCheck(Status.NO_CONDITIONS, Map.of());
    }

    public static SemanticCheck unavailable() {
        return new SemanticCheck(Status.UNAVAILABLE, Map.of());
    }

    public static SemanticCheck rateLimited(Instant retryAt) {
        return new SemanticCheck(Status.UNAVAILABLE, Map.of(), UnavailableReason.RATE_LIMITED, retryAt);
    }

    public static SemanticCheck notChecked() {
        return new SemanticCheck(Status.UNAVAILABLE, Map.of(), UnavailableReason.NOT_CHECKED, null);
    }

    public enum UnavailableReason {
        RATE_LIMITED, CHECK_FAILED, NOT_CHECKED
    }

    public enum Status {
        /** 요청사항이 비어 있어 확인할 조건이 없다. */
        NO_CONDITIONS,
        /** LLM이 확인했다(flags가 비어 있으면 겹치는 칸 없음). */
        CHECKED,
        /** 키 없음·호출 실패·한도 초과·잘못된 응답이거나, 제출 때 미리 받은 결과가 없다. */
        UNAVAILABLE
    }

    /**
     * @param condition 요청사항에서 그대로 옮긴 조건(서버가 원문에 있는지 확인함)
     * @param reason    어긋날 수 있는 이유 한 문장
     */
    public record Flag(String condition, String reason) {
    }
}
