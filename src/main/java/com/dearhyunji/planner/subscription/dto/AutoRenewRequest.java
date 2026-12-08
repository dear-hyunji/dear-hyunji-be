package com.dearhyunji.planner.subscription.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "자동 갱신(체험은 종료 후 프리미엄 자동 전환) 변경 요청")
public record AutoRenewRequest(
        @Schema(description = "자동 갱신 여부. 프리미엄에서 false면 기간 끝까지 유지 후 일반으로 바뀜", example = "false",
                requiredMode = Schema.RequiredMode.REQUIRED)
        Boolean autoRenew
) {
}
