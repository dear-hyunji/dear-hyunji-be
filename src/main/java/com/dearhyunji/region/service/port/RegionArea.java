package com.dearhyunji.region.service.port;

import java.util.Optional;
import java.util.Set;

/**
 * 여행권역 하나가 덮는 시·도·시·군·구. 카카오 주소("서울 구로구 구로동 …", "강원특별자치도 고성군 …")가 이 권역 안인지 판단한다.
 *
 * @param wholeSidos 시·도 전체가 들어가는 짧은 시·도 이름(부산·세종…)
 * @param sigungus   "시·도 시·군·구" 꼴(예: "서울 구로구", "경기 수원시")
 */
public record RegionArea(Set<String> wholeSidos, Set<String> sigungus) {

    public RegionArea {
        wholeSidos = Set.copyOf(wholeSidos);
        sigungus = Set.copyOf(sigungus);
    }

    /**
     * 주소가 이 권역 안이면 true, 밖이면 false. 주소가 없거나 시·도를 읽을 수 없으면 판단하지 않고 빈 값이다.
     * 구가 있는 시는 "경기 수원시 장안구"처럼 두 번째 낱말이 시라서 시 단위로 비교한다.
     */
    public Optional<Boolean> contains(String address) {
        if (address == null || address.isBlank()) {
            return Optional.empty();
        }
        String[] words = address.strip().split("\\s+");
        Optional<String> sido = shortSido(words[0]);
        if (sido.isEmpty()) {
            return Optional.empty();
        }
        if (wholeSidos.contains(sido.get())) {
            return Optional.of(true);
        }
        return Optional.of(words.length > 1 && sigungus.contains(sido.get() + " " + words[1]));
    }

    /** "서울특별시"·"서울" → "서울", "충청남도"·"충남" → "충남", "강원특별자치도" → "강원". 시·도가 아니면 빈 값. */
    static Optional<String> shortSido(String word) {
        if (word.length() >= 3 && "청라상".indexOf(word.charAt(1)) >= 0 && "북남".indexOf(word.charAt(2)) >= 0) {
            return Optional.of("" + word.charAt(0) + word.charAt(2));
        }
        if (word.length() < 2) {
            return Optional.empty();
        }
        String prefix = word.substring(0, 2);
        return SIDOS.contains(prefix) ? Optional.of(prefix) : Optional.empty();
    }

    private static final Set<String> SIDOS = Set.of(
            "서울", "부산", "대구", "인천", "광주", "대전", "울산", "세종",
            "경기", "강원", "충북", "충남", "전북", "전남", "경북", "경남", "제주");
}
