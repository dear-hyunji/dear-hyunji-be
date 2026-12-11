package com.dearhyunji.common.llm;

import java.util.regex.Pattern;

/**
 * 외부 LLM으로 보내는 자유 입력(메모·요청사항 등)에서 전화번호(휴대폰·지역번호, +82 포함)와 이메일을 가린다.
 * 가격·영업시간·날짜 같은 숫자는 그대로 둔다.
 */
public final class ContactMasker {

    public static final String MASK = "[연락처]";

    private static final Pattern PHONE = Pattern.compile(
            "(?<!\\d)(?:\\+82[-.\\s]?|0)\\d{1,2}[-.\\s]?\\d{3,4}[-.\\s]?\\d{4}(?!\\d)");
    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(?:\\.[\\w-]+)+");

    private ContactMasker() {
    }

    /** null이나 빈 값은 빈 문자열을 돌려준다. */
    public static String mask(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        return PHONE.matcher(EMAIL.matcher(text).replaceAll(MASK)).replaceAll(MASK);
    }
}
