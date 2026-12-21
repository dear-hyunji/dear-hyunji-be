package com.dearhyunji.planner.proposal.service.draft;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import org.springframework.stereotype.Component;

import com.dearhyunji.planner.proposal.domain.DraftContent;

/** proposals.draft_content JSON 변환. 서버가 만든 값만 저장하므로 읽기 실패는 데이터 손상이다. */
@Component
public class DraftContentCodec {

    private final ObjectMapper objectMapper;

    public DraftContentCodec(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public String write(DraftContent content) {
        try {
            return objectMapper.writeValueAsString(content);
        } catch (JacksonException exception) {
            throw new IllegalStateException("draft content encoding failed", exception);
        }
    }

    public DraftContent read(String json) {
        try {
            return objectMapper.readValue(json, DraftContent.class);
        } catch (JacksonException exception) {
            throw new IllegalStateException("draft content decoding failed", exception);
        }
    }
}
