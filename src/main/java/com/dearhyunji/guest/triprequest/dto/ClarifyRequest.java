package com.dearhyunji.guest.triprequest.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

public record ClarifyRequest(
        String notes,
        @Schema(description = "의뢰서에서 뺀 이동수단 라벨(선택). 요청사항과 어긋나면 어느 쪽인지 묻는다", nullable = true)
        List<String> excludedTransports) {

    public ClarifyRequest(String notes) {
        this(notes, null);
    }
}
