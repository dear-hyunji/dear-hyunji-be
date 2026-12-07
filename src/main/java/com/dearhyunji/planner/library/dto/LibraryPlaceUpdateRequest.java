package com.dearhyunji.planner.library.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import com.dearhyunji.planner.library.domain.ClosedDay;

@Schema(description = "장소함 메모와 정기 휴무 수정 요청")
public record LibraryPlaceUpdateRequest(
        @NotNull
        @Schema(description = "플래너 내부 메모(최대 1000자)", example = "휴무 없음 확인", maxLength = 1000,
                requiredMode = Schema.RequiredMode.REQUIRED)
        String memo,

        @NotNull
        @ArraySchema(
                arraySchema = @Schema(description = "확인한 정기 휴무 요일. operatingInfoConfirmed=false이면 빈 배열이어야 합니다.",
                        requiredMode = Schema.RequiredMode.REQUIRED),
                schema = @Schema(implementation = ClosedDay.class),
                uniqueItems = true)
        List<String> closedDays,

        @NotNull
        @Schema(description = "운영 정보 확인 완료 여부. true이면 확인 시각(closedDaysCheckedAt)을 현재 시각으로 갱신합니다.",
                example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
        Boolean operatingInfoConfirmed,

        @NotNull
        @Schema(description = "마지막으로 조회한 장소의 version. 그 사이 다른 곳에서 수정됐으면 409 PLACE_UPDATE_CONFLICT",
                example = "3", requiredMode = Schema.RequiredMode.REQUIRED)
        Long version
) {
}
