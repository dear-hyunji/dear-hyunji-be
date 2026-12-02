package com.dearhyunji.guest.profile.dto;

// 지역 표시용. 다음 PR(프로필 설정)에서 권역 구조(group, travelZone)로 바뀐다.
public record RegionResponse(String sido, String sigungu) {
}
