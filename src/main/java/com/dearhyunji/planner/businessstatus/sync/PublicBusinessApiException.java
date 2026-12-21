package com.dearhyunji.planner.businessstatus.sync;

/**
 * 인허가데이터 API 호출 실패. 메시지에 요청 주소를 넣지 않는다(주소에 서비스 키가 들어 있어 로그·DB에 남으면 안 됨).
 * 원인 예외도 주소가 담길 수 있어 붙이지 않는다.
 */
public class PublicBusinessApiException extends RuntimeException {

    public PublicBusinessApiException(String message) {
        super(message, null, false, false);
    }
}
