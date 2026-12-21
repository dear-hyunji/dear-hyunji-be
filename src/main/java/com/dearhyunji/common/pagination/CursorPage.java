package com.dearhyunji.common.pagination;

import java.util.List;

// cursor 목록 공통 응답. 마지막 페이지면 nextCursor = null, 빈 목록도 items = [].
public record CursorPage<T>(List<T> items, String nextCursor) {

    public CursorPage {
        items = List.copyOf(items);
    }
}
