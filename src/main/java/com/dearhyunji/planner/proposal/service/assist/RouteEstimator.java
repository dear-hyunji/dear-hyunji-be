package com.dearhyunji.planner.proposal.service.assist;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Set;
import java.util.stream.Collectors;

import com.dearhyunji.guest.triprequest.domain.Transport;
import com.dearhyunji.planner.businessstatus.matching.GeoDistance;
import com.dearhyunji.planner.proposal.domain.DraftContent;
import com.dearhyunji.planner.proposal.dto.RouteResultResponse;

/**
 * 칸 사이 이동을 좌표로 추정한다. 외부 길찾기 없이 직선거리 × 우회 계수로 도로 거리를 잡고 수단별 평균 속도로 시간을 낸다.
 * 가까우면 도보, 멀면 자차 → 대중교통 → 렌터카 → 택시 순으로 의뢰서에서 빼지 않은 수단을 고른다.
 */
public final class RouteEstimator {

    static final double DETOUR_FACTOR = 1.3;
    static final double WALK_MAX_METERS = 1_200;

    private static final String SINGLE_PLACE_NOTE = "장소가 2곳 이상이면 이동 시간을 계산해요.";
    private static final String ESTIMATE_NOTE = "직선거리로 계산해 실제 길과 다를 수 있어요.";
    private static final List<Transport> GROUND = List.of(
            Transport.WALK, Transport.OWN_CAR, Transport.RENTAL_CAR, Transport.PUBLIC_TRANSIT, Transport.TAXI);

    private RouteEstimator() {
    }

    /** 수단별 평균 속도(m/분)와 타고 내리는 데 드는 고정 시간(분). */
    enum Mode {
        WALK("도보", 75, 0),
        OWN_CAR("자차", 500, 3),
        RENTAL_CAR("렌터카", 500, 3),
        PUBLIC_TRANSIT("대중교통", 250, 8),
        TAXI("택시", 500, 5);

        final String label;
        final double metersPerMinute;
        final int overheadMinutes;

        Mode(String label, double metersPerMinute, int overheadMinutes) {
            this.label = label;
            this.metersPerMinute = metersPerMinute;
            this.overheadMinutes = overheadMinutes;
        }
    }

    public static List<RouteResultResponse> estimate(DraftContent content, Set<Transport> excluded) {
        List<RouteResultResponse> results = new ArrayList<>();
        for (DraftContent.Day day : content.days()) {
            results.add(day(day, excluded));
        }
        return results;
    }

    private static RouteResultResponse day(DraftContent.Day day, Set<Transport> excluded) {
        List<Stop> stops = day.items().stream()
                .map(item -> item.place() == null ? new Stop(null, null)
                        : new Stop(item.place().latitude(), item.place().longitude()))
                .toList();
        if (stops.size() < 2) {
            return new RouteResultResponse(day.day(), List.of(), SINGLE_PLACE_NOTE);
        }
        Set<String> used = new LinkedHashSet<>();
        List<String> legs = legs(stops, excluded, used);
        return new RouteResultResponse(day.day(), legs, note(excluded, used));
    }

    /** 제출된 칸처럼 좌표만 있을 때 쓴다. legs[i]는 i번째 칸에서 i+1번째 칸으로 가는 이동이다. */
    public static List<String> legs(List<Stop> stops, Set<Transport> excluded) {
        return legs(stops, excluded, new LinkedHashSet<>());
    }

    private static List<String> legs(List<Stop> stops, Set<Transport> excluded, Set<String> used) {
        List<String> legs = new ArrayList<>();
        for (int i = 0; i + 1 < stops.size(); i++) {
            Double meters = roadMeters(stops.get(i), stops.get(i + 1));
            if (meters == null) {
                legs.add("위치 확인 필요");
                continue;
            }
            Mode mode = choose(meters, excluded);
            if (mode == null) {
                legs.add("이동수단 확인 필요 · " + distance(meters));
                continue;
            }
            used.add(mode.label);
            legs.add(mode.label + " " + duration(minutes(meters, mode)) + " · " + distance(meters));
        }
        return legs;
    }

    /**
     * 두 칸 사이 추정 이동 시간(분). 좌표가 없거나 고를 이동수단이 없으면(탈것을 모두 뺐는데 도보 거리 밖) 빈 값이다.
     * 제출 검증(이동 시간 부족)과 여행자 상세의 잠긴 칸 이동이 legs와 같은 값을 쓴다.
     */
    public static OptionalInt minutes(Stop from, Stop to, Set<Transport> excluded) {
        Double meters = roadMeters(from, to);
        if (meters == null) {
            return OptionalInt.empty();
        }
        Mode mode = choose(meters, excluded);
        return mode == null ? OptionalInt.empty() : OptionalInt.of(minutes(meters, mode));
    }

    /** 두 칸 사이 추정 도로 거리(m, 직선거리 × {@value #DETOUR_FACTOR}). 좌표가 없으면 빈 값이다. 내 일정 동선 비교가 쓴다. */
    public static OptionalDouble meters(Stop from, Stop to) {
        Double meters = roadMeters(from, to);
        return meters == null ? OptionalDouble.empty() : OptionalDouble.of(meters);
    }

    /** 칸 하나의 좌표. 장소 정보가 없으면 둘 다 null이고 그 앞뒤 이동은 "위치 확인 필요"다. */
    public record Stop(BigDecimal latitude, BigDecimal longitude) {
    }

    static Mode choose(double roadMeters, Set<Transport> excluded) {
        boolean walk = !excluded.contains(Transport.WALK);
        if (walk && roadMeters <= WALK_MAX_METERS) {
            return Mode.WALK;
        }
        if (!excluded.contains(Transport.OWN_CAR)) {
            return Mode.OWN_CAR;
        }
        // 자차를 뺀 여행자는 차를 가져오지 않는다. 렌터카는 따로 빌려야 하니 대중교통을 먼저 쓰고,
        // 대중교통도 뺐을 때만 렌터카로 잡는다(#67: 자차 제외인데 렌터카로 추정).
        if (!excluded.contains(Transport.PUBLIC_TRANSIT)) {
            return Mode.PUBLIC_TRANSIT;
        }
        if (!excluded.contains(Transport.RENTAL_CAR)) {
            return Mode.RENTAL_CAR;
        }
        if (!excluded.contains(Transport.TAXI)) {
            return Mode.TAXI;
        }
        // 탈것을 모두 뺐어도 도보 거리가 아니면 걷게 두지 않는다(20km 도보 5시간 같은 안내 방지). 플래너가 직접 확인한다.
        return null;
    }

    static int minutes(double roadMeters, Mode mode) {
        return Math.max(1, (int) Math.ceil(roadMeters / mode.metersPerMinute) + mode.overheadMinutes);
    }

    private static Double roadMeters(Stop from, Stop to) {
        if (from.latitude() == null || from.longitude() == null
                || to.latitude() == null || to.longitude() == null) {
            return null;
        }
        double straight = GeoDistance.meters(from.latitude().doubleValue(), from.longitude().doubleValue(),
                to.latitude().doubleValue(), to.longitude().doubleValue());
        return straight * DETOUR_FACTOR;
    }

    static String distance(double meters) {
        if (meters < 1_000) {
            return Math.max(100, Math.round(meters / 100) * 100) + "m";
        }
        double km = meters / 1_000;
        if (km >= 10) {
            return Math.round(km) + "km";
        }
        long tenths = Math.round(km * 10);
        return tenths % 10 == 0 ? (tenths / 10) + "km" : (tenths / 10) + "." + (tenths % 10) + "km";
    }

    public static String duration(int minutes) {
        if (minutes < 60) {
            return minutes + "분";
        }
        int rest = minutes % 60;
        return (minutes / 60) + "시간" + (rest == 0 ? "" : " " + rest + "분");
    }

    private static String note(Set<Transport> excluded, Set<String> used) {
        String basis = used.isEmpty() ? "" : String.join("·", used) + " 기준으로 추정했어요. ";
        String excludedLabels = GROUND.stream()
                .filter(excluded::contains)
                .map(Transport::label)
                .collect(Collectors.joining("·"));
        String condition = excludedLabels.isEmpty() ? "" : excludedLabels + " 제외 조건에 맞춰 ";
        return condition + basis + ESTIMATE_NOTE;
    }
}
