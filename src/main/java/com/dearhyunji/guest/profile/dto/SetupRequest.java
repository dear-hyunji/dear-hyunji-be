package com.dearhyunji.guest.profile.dto;

// regionId는 문자열: 공개 JSON에서는 ID를 문자열로 주고받는다(ADR-0003).
// marketing은 안 보내면 null → 미동의로 처리.
public record SetupRequest(String nickname, String regionId, Boolean marketing) {
}
