package com.dearhyunji.guest.myplan.service;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;
import java.util.Set;

import com.dearhyunji.guest.myplan.dto.MyPlanOrderResponse.Route;
import com.dearhyunji.guest.myplan.service.port.MyPlanSlot;
import com.dearhyunji.guest.triprequest.domain.Transport;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.proposal.service.assist.RouteEstimator;

/**
 * 동선 최적화 전·후 비교. 거리·시간은 제안서 legs와 같은 RouteEstimator 기준(직선거리 × 1.3, 뺀 이동수단 반영)으로 칸 사이를 더한다.
 * 배지는 좌표·순서·시각만으로 코드가 판단할 수 있는 것만 붙인다(지리 지식이 필요한 "해안도로" 같은 배지는 없다).
 */
final class MyPlanRoute {

    static final String BACKTRACK = "되돌아가는 길";
    static final String LONG_LEG = "긴 이동 있음";
    static final String ALL_WALK = "모두 걸어서";

    static final String CLOSER = "가까운 곳끼리";
    static final String NO_BACKTRACK = "되돌아가지 않게";
    static final String MEALS_ON_TIME = "식사 시간에 식당";
    static final String STAY_LAST = "숙소는 마지막";
    static final String REPEATS_APART = "같은 곳은 시간 띄워서";

    /** 앞뒤 구간이 둘 다 이 거리 이상이고 방향이 거의 반대(약 135도 넘게 꺾임)면 되돌아가는 길로 본다. */
    static final double BACKTRACK_MIN_METERS = 500;
    static final double BACKTRACK_COS = -0.7;
    static final int LONG_LEG_MINUTES = 40;
    static final double WALK_MAX_METERS = 1_200;
    /** 이만큼은 줄어야 "가까운 곳끼리"라고 한다. */
    static final long CLOSER_MIN_METERS = 100;

    private MyPlanRoute() {
    }

    /** visits는 방문 순서대로. 같은 칸이 여러 번 올 수 있다. */
    static Route summarize(List<MyPlanSlot> visits, Set<Transport> excluded) {
        double meters = 0;
        int minutes = 0;
        boolean longLeg = false;
        boolean allWalk = visits.size() >= 2 && !excluded.contains(Transport.WALK);
        for (int i = 0; i + 1 < visits.size(); i++) {
            RouteEstimator.Stop from = stop(visits.get(i));
            RouteEstimator.Stop to = stop(visits.get(i + 1));
            OptionalDouble leg = RouteEstimator.meters(from, to);
            OptionalInt legMinutes = RouteEstimator.minutes(from, to, excluded);
            if (leg.isEmpty()) {
                allWalk = false;
                continue;
            }
            meters += leg.getAsDouble();
            allWalk &= leg.getAsDouble() <= WALK_MAX_METERS;
            if (legMinutes.isPresent()) {
                minutes += legMinutes.getAsInt();
                longLeg |= legMinutes.getAsInt() >= LONG_LEG_MINUTES;
            }
        }
        List<String> badges = new ArrayList<>();
        if (backtracks(visits)) {
            badges.add(BACKTRACK);
        }
        if (longLeg) {
            badges.add(LONG_LEG);
        }
        if (allWalk) {
            badges.add(ALL_WALK);
        }
        return new Route(Math.round(meters), minutes, List.copyOf(badges));
    }

    /** after 순서가 무엇을 노렸는지. times[i]는 after[i] 방문의 시각(HH:mm). */
    static List<String> intents(Route before, Route after, List<MyPlanSlot> afterVisits, List<String> times) {
        List<String> intents = new ArrayList<>();
        if (before.distanceM() - after.distanceM() >= CLOSER_MIN_METERS) {
            intents.add(CLOSER);
        }
        if (before.badges().contains(BACKTRACK) && !after.badges().contains(BACKTRACK)) {
            intents.add(NO_BACKTRACK);
        }
        if (mealsOnTime(afterVisits, times)) {
            intents.add(MEALS_ON_TIME);
        }
        if (afterVisits.size() >= 2 && afterVisits.getLast().category() == PlaceCategory.ACCOMMODATION) {
            intents.add(STAY_LAST);
        }
        Set<Long> seen = new HashSet<>();
        if (afterVisits.stream().anyMatch(slot -> !seen.add(slot.slotId()))) {
            intents.add(REPEATS_APART);
        }
        return List.copyOf(intents);
    }

    private static boolean mealsOnTime(List<MyPlanSlot> visits, List<String> times) {
        boolean anyRestaurant = false;
        for (int i = 0; i < visits.size(); i++) {
            if (visits.get(i).category() != PlaceCategory.RESTAURANT) {
                continue;
            }
            anyRestaurant = true;
            if (!mealTime(times.get(i))) {
                return false;
            }
        }
        return anyRestaurant;
    }

    /** 점심 11~14시, 저녁 17~20시(MyPlanOrderService 프롬프트와 같은 기준). */
    static boolean mealTime(String time) {
        if (time == null || time.length() < 2) {
            return false;
        }
        int hour = Integer.parseInt(time.substring(0, 2));
        return (hour >= 11 && hour < 14) || (hour >= 17 && hour < 20);
    }

    private static boolean backtracks(List<MyPlanSlot> visits) {
        for (int i = 1; i + 1 < visits.size(); i++) {
            MyPlanSlot a = visits.get(i - 1);
            MyPlanSlot b = visits.get(i);
            MyPlanSlot c = visits.get(i + 1);
            if (!located(a) || !located(b) || !located(c)) {
                continue;
            }
            double first = RouteEstimator.meters(stop(a), stop(b)).orElse(0);
            double second = RouteEstimator.meters(stop(b), stop(c)).orElse(0);
            if (first < BACKTRACK_MIN_METERS || second < BACKTRACK_MIN_METERS) {
                continue;
            }
            double[] u = vector(a, b);
            double[] v = vector(b, c);
            double cos = (u[0] * v[0] + u[1] * v[1]) / (Math.hypot(u[0], u[1]) * Math.hypot(v[0], v[1]));
            if (cos < BACKTRACK_COS) {
                return true;
            }
        }
        return false;
    }

    /** 위도에 따른 경도 축소를 반영한 평면 방향. 크기는 상관없고 방향만 본다. */
    private static double[] vector(MyPlanSlot from, MyPlanSlot to) {
        double lat = Math.toRadians(from.latitude().doubleValue());
        double dx = (to.longitude().doubleValue() - from.longitude().doubleValue()) * Math.cos(lat);
        double dy = to.latitude().doubleValue() - from.latitude().doubleValue();
        return new double[] {dx, dy};
    }

    private static boolean located(MyPlanSlot slot) {
        return slot.latitude() != null && slot.longitude() != null;
    }

    private static RouteEstimator.Stop stop(MyPlanSlot slot) {
        return new RouteEstimator.Stop(slot.latitude(), slot.longitude());
    }
}
