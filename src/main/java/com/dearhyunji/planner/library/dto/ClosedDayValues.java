package com.dearhyunji.planner.library.dto;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.PlaceLibraryErrorCode;

/**
 * 공개 API의 정기 휴무 요일 문자열과 도메인 Enum 사이 변환.
 * 요일 형식 오류는 JSON 역직렬화 단계의 공통 BAD_REQUEST가 아니라 계약상 INVALID_CLOSED_DAYS로 응답한다.
 */
public final class ClosedDayValues {

    private ClosedDayValues() {
    }

    public static Set<ClosedDay> parse(List<String> values) {
        Set<ClosedDay> parsed = EnumSet.noneOf(ClosedDay.class);
        for (String value : values) {
            if (value == null) {
                throw new ApiException(PlaceLibraryErrorCode.INVALID_CLOSED_DAYS);
            }
            try {
                parsed.add(ClosedDay.valueOf(value));
            } catch (IllegalArgumentException invalidDay) {
                throw new ApiException(PlaceLibraryErrorCode.INVALID_CLOSED_DAYS);
            }
        }
        return parsed;
    }

    /** 월요일부터 일요일 순으로 고정해 응답 배열 순서를 안정적으로 유지한다. */
    public static List<ClosedDay> sorted(Collection<ClosedDay> days) {
        return days.isEmpty() ? List.of() : List.copyOf(EnumSet.copyOf(days));
    }
}
