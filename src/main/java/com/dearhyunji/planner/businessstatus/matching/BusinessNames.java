package com.dearhyunji.planner.businessstatus.matching;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 상호 정규화 (ADR-0006 4절): 법인 표기·괄호와 그 안 내용·공백·특수문자를 빼고 영문은 소문자로.
 * 예: "(주)스타벅스 강릉점 [2층]" → "스타벅스강릉점"
 */
public final class BusinessNames {

    // "주)비사벌"처럼 여는 괄호가 빠진 법인 표기도 상호 앞에서는 지운다.
    private static final Pattern CORPORATION = Pattern.compile("\\(주\\)|㈜|주식회사|\\(유\\)|유한회사|(?:^|\\s)주\\)");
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
        return lettersAndDigits(withoutBrackets);
    }

    /**
     * 괄호 안 내용을 남긴 정규화. "아마스빈버블티(선덕고점)"·"REK(렉)"처럼 지점명이나 한글 상호가 괄호 안에 있을 때
     * 이름 유사도에만 쓴다.
     */
    public static String normalizeKeepingBrackets(String name) {
        if (name == null) {
            return "";
        }
        return lettersAndDigits(CORPORATION.matcher(name).replaceAll(""));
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

    /**
     * 이름 유사도(0~1): 두 글자씩 끊은 조각 중 겹치는 수 ÷ 짧은 쪽 조각 수.
     * 한쪽 상호의 첫 두 글자가 다른 쪽에 없으면 0이다. 같은 건물의 다른 가게가 지점명("청량리롯데캐슬점")만 겹쳐
     * 높은 점수를 받지 않게 한다. 조각이 2개 미만(3자 미만)인 이름도 0이다.
     */
    public static double similarity(String a, String b) {
        if (a.length() < 3 || b.length() < 3 || !sharesLeadingPair(a, b)) {
            return 0;
        }
        Set<String> left = bigrams(a);
        Set<String> right = bigrams(b);
        int smaller = Math.min(left.size(), right.size());
        left.retainAll(right);
        return (double) left.size() / smaller;
    }

    private static boolean sharesLeadingPair(String a, String b) {
        return b.contains(a.substring(0, 2)) || a.contains(b.substring(0, 2));
    }

    private static Set<String> bigrams(String value) {
        Set<String> result = new HashSet<>();
        for (int i = 0; i + 2 <= value.length(); i++) {
            result.add(value.substring(i, i + 2));
        }
        return result;
    }

    private static String lettersAndDigits(String value) {
        return NOT_LETTER_OR_DIGIT.matcher(value).replaceAll("").toLowerCase(Locale.ROOT);
    }
}
