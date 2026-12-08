package com.dearhyunji.planner.subscription.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "프리미엄 구독 시작 요청")
public record PremiumStartRequest(
        @Schema(description = "구매할 요금제. 현재는 PREMIUM만 허용", example = "PREMIUM",
                allowableValues = "PREMIUM", requiredMode = Schema.RequiredMode.REQUIRED)
        String plan
) {
}
