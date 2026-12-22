package com.dearhyunji.planner.library.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import com.dearhyunji.planner.library.domain.ClosedDay;

@Schema(description = "장소함 등록 요청")
public record LibraryPlaceRequest(
        @NotBlank
        @Schema(description = "카카오 장소 검색 응답에서 받은 10분 유효 장소 토큰. 프론트는 해석하지 않고 그대로 전달합니다.",
                requiredMode = Schema.RequiredMode.REQUIRED)
        String placeToken,

        @NotNull
        @Schema(description = "플래너 내부 메모(최대 1000자). Guest에게 공개되지 않습니다.",
                example = "2층 창가, 평일 오전이 조용함", maxLength = 1000,
                requiredMode = Schema.RequiredMode.REQUIRED)
        String memo,

        @NotNull
        @ArraySchema(
                arraySchema = @Schema(description = "확인한 정기 휴무 요일. operatingInfoConfirmed=false이면 빈 배열이어야 하고, "
                        + "true이면서 빈 배열은 '정기 휴무 없음'을 확인한 것입니다.",
                        requiredMode = Schema.RequiredMode.REQUIRED),
                schema = @Schema(implementation = ClosedDay.class),
                uniqueItems = true)
        List<String> closedDays,

        @NotNull
        @Schema(description = "카카오맵 장소 페이지 또는 매장 공식 채널에서 최신 운영 정보를 확인했는지 여부",
                example = "true", requiredMode = Schema.RequiredMode.REQUIRED)
        Boolean operatingInfoConfirmed,

        @ArraySchema(arraySchema = @Schema(description = "선택. 요일별 영업 시간(요일마다 한 번). 비우거나 빼면 모름. operatingInfoConfirmed=false이면 빈 배열이어야 하고, 정기 휴무 요일의 시간은 저장하지 않습니다."),
                schema = @Schema(implementation = OpeningHoursValue.class))
        List<OpeningHoursValue> openingHours
) {
    public LibraryPlaceRequest(String placeToken, String memo, List<String> closedDays, Boolean operatingInfoConfirmed) {
        this(placeToken, memo, closedDays, operatingInfoConfirmed, null);
    }
}
