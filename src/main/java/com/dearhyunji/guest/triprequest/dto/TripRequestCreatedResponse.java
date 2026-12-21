package com.dearhyunji.guest.triprequest.dto;

// 공개 JSON의 ID는 문자열(ADR-0003). 프론트는 이 id로 상세 화면으로 넘어간다.
public record TripRequestCreatedResponse(String id) {
}
