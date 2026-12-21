package com.dearhyunji.planner.businessstatus.sync;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import com.dearhyunji.planner.businessstatus.domain.PublicBusinessSource;

/** 인허가데이터 Open API 한 페이지 조회. 실패는 {@link PublicBusinessApiException}으로 알린다. */
public interface PublicBusinessApi {

    /**
     * @param updatedSince 이 시점 이후 갱신된 행만(DAT_UPDT_PNT &gt;=)
     */
    Page fetch(PublicBusinessSource source, String path, int pageNo, int pageSize, LocalDateTime updatedSince);

    /** @param items 응답 item 한 건씩(필드명 → 문자열). {@link PublicBusinessRecordMapper} 입력 모양이다. */
    record Page(int totalCount, List<Map<String, String>> items) {

        public Page {
            items = List.copyOf(items);
        }
    }
}
