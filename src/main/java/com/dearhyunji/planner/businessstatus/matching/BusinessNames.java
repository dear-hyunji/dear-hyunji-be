package com.dearhyunji.planner.businessstatus.matching;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 상호 정규화 (ADR-0006 4절): 법인 표기·괄호와 그 안 내용·공백·특수문자를 빼고 영문은 소문자로.
 * 예: "(주)스타벅스 강릉점 [2층]" → "스타벅스강릉점"
 */
public final class BusinessNames {

    private static final Pattern CORPORATION = Pattern.compile("\\(주\\)|㈜|주식회사");
    private static final Pattern BRACKETED = Pattern.compile("\\([^)]*\\)|\\[[^]]*]|\\{[^}]*}|<[^>]*>");
    private static final Pattern NOT_LETTER_OR_DIGIT = Pattern.compile("[^\\p{L}\\p{N}]");

    private BusinessNames() {
    }

    public static String normalize(String name) {
        if (name == null) {
            return "";
        }
        String withoutCorporation = CORPORATION.matcher(name).replaceAll("");
        String withoutBrackets = BRACKETED.matcher(withoutCorporation).replaceAll("");
        return NOT_LETTER_OR_DIGIT.matcher(withoutBrackets).replaceAll("").toLowerCase(Locale.ROOT);
    }

    /** 약한 일치: 2자 이상인 쪽이 다른 쪽에 들어 있다. 같은 경우는 강한 일치 쪽에서 먼저 본다. */
    public static boolean oneContainsOther(String a, String b) {
        if (a.isEmpty() || b.isEmpty()) {
            return false;
        }
        String shorter = a.length() <= b.length() ? a : b;
        String longer = shorter == a ? b : a;
        return shorter.length() >= 2 && longer.contains(shorter);
    }
}
