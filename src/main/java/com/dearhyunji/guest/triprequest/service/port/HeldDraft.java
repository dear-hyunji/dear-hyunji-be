package com.dearhyunji.guest.triprequest.service.port;

/**
 * 의뢰서를 고치는 동안 잠시 들고 있는 플래너 임시저장. 내용(content)은 Proposal 쪽만 읽는다.
 * 권역 줄이 다시 만들어지므로 수정 전에 지우고, 수정 뒤 같은 권역이 남아 있으면 새 권역 줄에 다시 만든다.
 */
public record HeldDraft(long plannerId, long regionId, String content) {
}
