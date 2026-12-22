package com.dearhyunji.planner.library.domain;

import org.springframework.http.HttpStatus;

import com.dearhyunji.common.exception.ErrorCode;

public enum PlaceLibraryErrorCode implements ErrorCode {
    INVALID_CLOSED_DAYS(HttpStatus.BAD_REQUEST, "운영 정보를 확인하지 않은 상태에서는 휴무 요일을 저장할 수 없어요."),
    INVALID_OPENING_HOURS(HttpStatus.BAD_REQUEST,
            "영업 시간은 요일마다 한 번, 00:00~23:59 사이로 오픈과 마감을 다르게 적어 주세요. 운영 정보를 확인해야 저장돼요."),
    MEMO_TOO_LONG(HttpStatus.BAD_REQUEST, "장소 메모는 1000자 이하로 입력해 주세요."),
    LIBRARY_PLACE_NOT_FOUND(HttpStatus.NOT_FOUND, "현재 장소함에서 해당 장소를 찾을 수 없어요."),
    LIBRARY_FULL(HttpStatus.CONFLICT, "장소함에는 활성 장소를 최대 300곳까지 저장할 수 있어요."),
    DUPLICATE_PLACE(HttpStatus.CONFLICT, "이미 장소함에 저장된 장소예요."),
    PLACE_UPDATE_CONFLICT(HttpStatus.CONFLICT, "장소가 다른 요청에서 수정됐어요. 최신 정보를 다시 확인해 주세요."),
    PLACE_CLOSED(HttpStatus.UNPROCESSABLE_CONTENT, "공공데이터에서 이미 폐업한 장소로 확인돼 담을 수 없어요.");

    private final HttpStatus status;
    private final String message;

    PlaceLibraryErrorCode(HttpStatus status, String message) {
        this.status = status;
        this.message = message;
    }

    @Override
    public HttpStatus status() {
        return status;
    }

    @Override
    public String code() {
        return name();
    }

    @Override
    public String message() {
        return message;
    }
}
