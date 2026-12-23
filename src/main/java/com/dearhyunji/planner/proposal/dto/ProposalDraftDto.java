package com.dearhyunji.planner.proposal.dto;

import java.math.BigDecimal;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

import com.dearhyunji.planner.library.dto.OpeningHoursValue;

/**
 * 프론트 ProposalDraft와 같은 모양. 요청과 응답에 함께 쓴다.
 * 요청에서 id·locked와 칸의 kakaoId·name·category는 무시하고 서버가 장소함·placeToken으로 다시 채운다.
 */
public record ProposalDraftDto(
        @Schema(description = "제안서 ID. 아직 저장한 적이 없으면 null", nullable = true) String id,
        @Schema(description = "의뢰서 ID") String requestId,
        List<DraftDayDto> days,
        @Schema(description = "전체 열기 가격(도장). 가린 칸 가격 합계 이하") Integer fullPrice,
        @Schema(description = "열람됐거나 의뢰서가 마감돼 더 고칠 수 없음") Boolean locked,
        @Schema(description = "여행자가 의뢰서를 고쳐 서버가 작업본을 옮겼을 때 보여 줄 안내. 다시 저장하면 사라진다. "
                + "저장 요청에서는 무시한다", nullable = true) String notice
) {

    public ProposalDraftDto(String id, String requestId, List<DraftDayDto> days, Integer fullPrice, Boolean locked) {
        this(id, requestId, days, fullPrice, locked, null);
    }

    public record DraftDayDto(
            Integer day,
            @Schema(description = "YYYY-MM-DD") String date,
            List<DraftItemDto> items
    ) {
    }

    public record DraftItemDto(
            @Schema(description = "칸 ID. 프론트가 만든 값을 그대로 돌려준다") String id,
            @Schema(description = "LIBRARY 또는 KAKAO_DIRECT") String source,
            @Schema(description = "LIBRARY일 때 장소함 장소 ID", nullable = true) String placeId,
            @Schema(description = "KAKAO_DIRECT로 새로 고른 장소의 카카오 검색 토큰. 저장 후 응답에서는 null",
                    nullable = true) String placeToken,
            String kakaoId,
            String name,
            @Schema(description = "식당, 카페, 숙소, 볼거리, 즐길거리, 쇼핑") String category,
            @Schema(description = "HH:mm") String time,
            @Schema(description = "아침, 점심, 저녁 또는 null", nullable = true) String meal,
            @Schema(description = "게스트에게 보이는 추천 문구(500자 이하)") String memo,
            Boolean blind,
            Boolean ownerRecommended,
            @Schema(description = "가린 칸 가격 0~10도장. 공개 칸은 0") Integer price,
            @Schema(description = "가린 칸에 보이는 힌트(100자 이하)") String hint,
            @Schema(description = "AI 확인 필요 항목에 대한 플래너 대응(500자 이하)") String response,
            @Schema(description = "정기 휴무 요일. LIBRARY는 장소함 값으로 채운다") List<String> closedDays,
            @Schema(description = "운영 정보 확인 여부. LIBRARY는 장소함 값으로 채운다") Boolean operatingInfoConfirmed,
            @Schema(description = "요일별 영업 시간. LIBRARY는 장소함 값으로 채운다. KAKAO_DIRECT는 선택이며 빼면(null) "
                    + "같은 장소로 저장한 값을 그대로 두고, 운영 정보를 확인했을 때만 받는다", nullable = true)
            List<OpeningHoursValue> openingHours,
            @Schema(description = "위도(WGS84). 응답 전용: 작업본을 저장할 때의 장소 좌표(장소함 칸도 저장 때 값). 요청에 보내도 무시한다",
                    nullable = true, accessMode = Schema.AccessMode.READ_ONLY) BigDecimal latitude,
            @Schema(description = "경도(WGS84). 응답 전용, 요청에 보내도 무시한다",
                    nullable = true, accessMode = Schema.AccessMode.READ_ONLY) BigDecimal longitude
    ) {
        public DraftItemDto(String id, String source, String placeId, String placeToken, String kakaoId, String name,
                String category, String time, String meal, String memo, Boolean blind, Boolean ownerRecommended,
                Integer price, String hint, String response, List<String> closedDays, Boolean operatingInfoConfirmed) {
            this(id, source, placeId, placeToken, kakaoId, name, category, time, meal, memo, blind, ownerRecommended,
                    price, hint, response, closedDays, operatingInfoConfirmed, null);
        }

        public DraftItemDto(String id, String source, String placeId, String placeToken, String kakaoId, String name,
                String category, String time, String meal, String memo, Boolean blind, Boolean ownerRecommended,
                Integer price, String hint, String response, List<String> closedDays, Boolean operatingInfoConfirmed,
                List<OpeningHoursValue> openingHours) {
            this(id, source, placeId, placeToken, kakaoId, name, category, time, meal, memo, blind, ownerRecommended,
                    price, hint, response, closedDays, operatingInfoConfirmed, openingHours, null, null);
        }
    }
}
