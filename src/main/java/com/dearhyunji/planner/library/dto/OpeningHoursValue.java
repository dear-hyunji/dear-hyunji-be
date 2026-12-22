package com.dearhyunji.planner.library.dto;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import io.swagger.v3.oas.annotations.media.Schema;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.OpeningHours;
import com.dearhyunji.planner.library.domain.PlaceLibraryErrorCode;

/** 공개 API의 요일별 영업 시간. 요일·시각 형식 오류는 INVALID_OPENING_HOURS로 응답한다. */
@Schema(description = "요일별 영업 시간. 마감이 오픈보다 이르면 자정을 넘겨 닫습니다(18:00~02:00).")
public record OpeningHoursValue(
        @Schema(implementation = ClosedDay.class, example = "MONDAY") String day,
        @Schema(description = "오픈 시각 HH:mm", example = "10:00") String open,
        @Schema(description = "마감 시각 HH:mm. 오픈과 같으면 안 됩니다. 24시간은 00:00~23:59", example = "21:00") String close
) {
    private static final Pattern HH_MM = Pattern.compile("([01]\\d|2[0-3]):[0-5]\\d");

    /** null이면 null(수정 요청에서 '바꾸지 않음'). 같은 요일이 두 번이면 거절한다. */
    public static Map<ClosedDay, OpeningHours> parse(List<OpeningHoursValue> values) {
        if (values == null) {
            return null;
        }
        Map<ClosedDay, OpeningHours> parsed = new EnumMap<>(ClosedDay.class);
        for (OpeningHoursValue value : values) {
            if (value == null || value.day() == null || !time(value.open()) || !time(value.close())
                    || value.open().equals(value.close())) {
                throw new ApiException(PlaceLibraryErrorCode.INVALID_OPENING_HOURS);
            }
            ClosedDay day;
            try {
                day = ClosedDay.valueOf(value.day());
            } catch (IllegalArgumentException invalidDay) {
                throw new ApiException(PlaceLibraryErrorCode.INVALID_OPENING_HOURS);
            }
            if (parsed.put(day, new OpeningHours(LocalTime.parse(value.open()), LocalTime.parse(value.close()))) != null) {
                throw new ApiException(PlaceLibraryErrorCode.INVALID_OPENING_HOURS);
            }
        }
        return parsed;
    }

    /** 월→일 순서. */
    public static List<OpeningHoursValue> sorted(Map<ClosedDay, OpeningHours> hours) {
        if (hours.isEmpty()) {
            return List.of();
        }
        Map<ClosedDay, OpeningHours> ordered = new EnumMap<>(ClosedDay.class);
        ordered.putAll(hours);
        List<OpeningHoursValue> values = new ArrayList<>();
        ordered.forEach((day, value) ->
                values.add(new OpeningHoursValue(day.name(), value.open().toString(), value.close().toString())));
        return List.copyOf(values);
    }

    private static boolean time(String value) {
        return value != null && HH_MM.matcher(value).matches();
    }
}
