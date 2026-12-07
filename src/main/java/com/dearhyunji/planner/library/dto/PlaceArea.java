package com.dearhyunji.planner.library.dto;

import java.util.ArrayList;
import java.util.List;

/**
 * 카카오 지번 주소에서 목록 표시용 지역명을 만든다.
 * 예: "강원특별자치도 강릉시 초당동 309-1" → "강릉시 초당동", "강원 강릉시 사천면 산 12" → "강릉시 사천면".
 * 정확한 주소는 addressName·roadAddressName으로 따로 내려가므로 여기서는 시·도와 번지만 뺀다.
 */
public final class PlaceArea {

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
            if ("산".equals(token) || token.chars().anyMatch(Character::isDigit)) {
                break;
            }
            area.add(token);
        }
        return area.isEmpty() ? addressName.trim() : String.join(" ", area);
    }
}
