package com.dearhyunji.common.llm;

import java.util.Optional;

/**
 * 외부 LLM 게이트웨이(Planner·Guest 공용, 소유 홍정현). 지시문(system)과 데이터(user)를 나눠 보내 사용자 입력이 지시문이 되지 않게 한다.
 * 키가 없거나 호출·응답이 실패하면 빈 값을 돌려주며 예외를 던지지 않는다. 호출하는 쪽이 규칙 기반 결과로 대체한다.
 */
public interface LlmClient {

    /** JSON 객체 하나로 답하라고 요청하고, 받은 JSON 문자열을 그대로 돌려준다. 내용 검증은 호출하는 쪽 몫이다. */
    Optional<String> completeJson(String systemPrompt, String userData);
}
