package com.dearhyunji.planner.library.dto;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 카카오 지번 주소에서 목록 표시용 지역명을 만든다.
 * 예: "강원특별자치도 강릉시 초당동 309-1" → "강릉시 초당동", "강원 강릉시 사천면 산 12" → "강릉시 사천면".
 * 정확한 주소는 addressName·roadAddressName으로 따로 내려가므로 여기서는 시·도와 번지만 뺀다.
 */
public final class PlaceArea {

    /** 번지: "12", "309-1", "산12", "산12-3" */
    private static final Pattern LOT_NUMBER = Pattern.compile("산?\\d+(-\\d+)?");

    private PlaceArea() {
    }

    public static String from(String addressName) {
        if (addressName == null || addressName.isBlank()) {
            return addressName;
        }
        String[] tokens = addressName.trim().split("\\s+");
        List<String> area = new ArrayList<>();
        for (int i = 1; i < tokens.length; i++) {
            String token = tokens[i];
            // '종로3가', '성수동2가'처럼 숫자가 든 법정동은 남기고, 토큰 전체가 번지일 때만 멈춘다.
            if ("산".equals(token) || LOT_NUMBER.matcher(token).matches()) {
                break;
            }
            area.add(token);
        }
        return area.isEmpty() ? addressName.trim() : String.join(" ", area);
    }
}
