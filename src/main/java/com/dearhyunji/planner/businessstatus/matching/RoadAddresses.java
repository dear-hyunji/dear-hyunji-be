package com.dearhyunji.planner.businessstatus.matching;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 도로명 주소를 "도로명 + 건물번호"만 남긴다 (ADR-0006 4절). 시·도·시군구와 층·호·괄호 참고항목은 버린다.
 * 예: "충청북도 청주시 흥덕구 강서로 118, 2층 205호 (강서동)" → "강서로118",
 *     카카오 "서울 중구 소공로 63" → "소공로63". 공공데이터와 카카오의 시·도 표기 차이(서울특별시/서울)를 없앤다.
 */
public final class RoadAddresses {

    private static final Pattern REFERENCE = Pattern.compile("\\([^)]*\\)");
    // 도로명(…로·…길, 숫자·번길 포함) 뒤에 선택적 "지하"와 본번[-부번]
    private static final Pattern ROAD_AND_NUMBER = Pattern.compile(
            "(?:^|\\s)([가-힣A-Za-z0-9.·]+(?:로|길))\\s*(지하\\s*)?(\\d+(?:-\\d+)?)(?=$|[\\s,])");

    private RoadAddresses() {
    }

    /** 도로명과 건물번호를 찾지 못하면 null. 그런 행은 좌표로만 후보가 된다. */
    public static String normalize(String roadAddress) {
        if (roadAddress == null || roadAddress.isBlank()) {
            return null;
        }
        String head = REFERENCE.matcher(roadAddress).replaceAll(" ");
        int comma = head.indexOf(',');
        if (comma >= 0) {
            head = head.substring(0, comma);
        }
        Matcher matcher = ROAD_AND_NUMBER.matcher(head.trim());
        String found = null;
        while (matcher.find()) {
            // 시군구 뒤 마지막 "도로명 번호" 쌍을 쓴다.
            found = matcher.group(1) + (matcher.group(2) == null ? "" : "지하") + matcher.group(3);
        }
        return found;
    }
}
