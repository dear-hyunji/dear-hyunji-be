package com.dearhyunji.guest.profile.dto;

// regionId는 문자열: 공개 JSON에서는 ID를 문자열로 주고받는다(ADR-0003).
// 필수 3개(ageOver14·serviceTerms·privacyPolicy)는 true로 와야만 통과. 안 보내면 미동의.
// marketing은 안 보내면 null → 미동의로 처리.
public record SetupRequest(String nickname, String regionId,
        Boolean ageOver14, Boolean serviceTerms, Boolean privacyPolicy, Boolean marketing) {
}
