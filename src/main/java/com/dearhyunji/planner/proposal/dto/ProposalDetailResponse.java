package com.dearhyunji.planner.proposal.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** 프론트 Proposal과 같은 모양. 열지 않은 가린 칸은 서버가 place를 비우고 mapPos를 대략 위치로만 보낸다. */
public record ProposalDetailResponse(
        String id,
        String requestId,
        @Schema(description = "제안서 권역 이름 + \" 현지\"") String plannerLabel,
        @Schema(description = "체험·프리미엄 구독 중인 현지") boolean premium,
        @Schema(description = "현지가 받은 가장 최근 글 후기(연락처 가림). 없으면 null") Review review,
        List<Day> days,
        @Schema(description = "제출 때 정한 전체 열기 가격") int fullPriceOriginal,
        @Schema(description = "지금 전체 열기를 누르면 낼 도장. 모두 열었으면 0") int fullPriceNow,
        @Schema(description = "아직 열지 않은 가린 칸 수") int lockedCount
) {

    public record Review(String text, String meta) {
    }

    public record Day(
            int day,
            String date,
            List<Slot> slots,
            @Schema(description = "legs[i]는 i번째 칸에서 i+1번째 칸으로 가는 이동(좌표 직선거리 추정)") List<String> legs
    ) {
    }

    public record Slot(
            String id,
            @Schema(description = "Day 안 순서(1부터)") int order,
            String time,
            String meal,
            @Schema(description = "식당·카페·숙소·볼거리·즐길거리·쇼핑") String category,
            Badge badge,
            @Schema(description = "제출 때 장소의 공공데이터(인허가) 확인 상태: KAKAO_ONLY, PUBLIC_DATA_VERIFIED. badge.source와 따로 본다. 잠긴 칸도 내려 준다")
            String verification,
            boolean ownerRecommended,
            boolean blind,
            @Schema(description = "열지 않은 가린 칸을 지금 열 때 낼 도장(min(칸 가격, 남은 전체가)). 열린 칸은 0") int price,
            @Schema(description = "가린 칸의 힌트. 공개 칸은 null") String hint,
            @Schema(description = "공개 칸이거나 이 여행자가 연 칸") boolean unlocked,
            @Schema(description = "열린 칸만. 열지 않은 가린 칸은 null") Place place,
            @Schema(description = "지도 위 0~100 상대 위치. 열지 않은 칸은 10 단위로 반올림한 대략 위치") MapPos mapPos
    ) {
    }

    public record Badge(
            @Schema(description = "PASS, CHECK") String kind,
            @Schema(description = "PUBLIC_DATA, AI, RULE(플래너가 확인한 운영 정보) [BE 추가]") String source
    ) {
    }

    public record Place(
            String name,
            @Schema(description = "식당·카페·숙소·볼거리·즐길거리·쇼핑") String category,
            String addressName,
            String roadAddressName,
            double latitude,
            double longitude,
            String phone,
            String placeUrl,
            @Schema(description = "현지가 여행자에게 남긴 말") String note
    ) {
    }

    public record MapPos(int x, int y) {
    }
}
