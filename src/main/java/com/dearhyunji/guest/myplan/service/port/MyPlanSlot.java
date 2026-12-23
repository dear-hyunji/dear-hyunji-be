package com.dearhyunji.guest.myplan.service.port;

import java.math.BigDecimal;
import java.time.LocalDate;

import com.dearhyunji.planner.library.domain.PlaceCategory;

/**
 * 내 일정 후보로 쓰는 제출본 칸 하나.
 *
 * @param hint 가린 칸의 힌트. 공개 칸이면 빈 문자열
 * @param name 장소 이름. 가린 칸도 들어오며 열람 여부는 MyPlan이 판단한다
 * @param kakaoPlaceId 카카오 장소 ID. 가린 칸도 들어오며 열람 여부는 MyPlan이 판단한다
 * @param note 현지가 칸에 적은 한 줄 설명. 가린 칸도 들어오며 열람 여부는 MyPlan이 판단한다
 */
public record MyPlanSlot(
        long slotId,
        long proposalId,
        LocalDate visitDate,
        String time,
        PlaceCategory category,
        boolean blind,
        String hint,
        String name,
        BigDecimal latitude,
        BigDecimal longitude,
        String kakaoPlaceId,
        String note
) {
}
