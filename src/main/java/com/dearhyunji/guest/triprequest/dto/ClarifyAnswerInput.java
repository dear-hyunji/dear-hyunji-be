package com.dearhyunji.guest.triprequest.dto;

// AI 되묻기 질문 하나에 유빈이가 고른 답. dto.md의 ClarifyAnswer와 같은 모양.
public record ClarifyAnswerInput(String quote, String question, String answer) {
}
