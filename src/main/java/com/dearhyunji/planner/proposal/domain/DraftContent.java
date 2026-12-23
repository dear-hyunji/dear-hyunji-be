package com.dearhyunji.planner.proposal.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.OpeningHours;
import com.dearhyunji.planner.library.domain.PlaceCategory;

/**
 * 플래너가 작업 중인 제안서 내용. proposals.draft_content에 JSON으로 저장한다.
 * 장소 정보는 저장 시점에 서버가 채운 값이며, 제출할 때 장소함을 다시 읽어 최신 snapshot으로 바꾼다.
 * notice는 서버가 작업본을 대신 고쳤을 때(여행자가 의뢰서를 고쳐 날짜를 옮김) 플래너에게 한 번 보여 줄 안내다.
 * 플래너가 다시 저장하면 사라진다. 예전 JSON에는 없어 null이다.
 */
public record DraftContent(int fullPrice, List<Day> days, String notice) {

    public DraftContent {
        days = List.copyOf(days);
    }

    public DraftContent(int fullPrice, List<Day> days) {
        this(fullPrice, days, null);
    }

    public static DraftContent empty(List<LocalDate> dates) {
        List<Day> days = new ArrayList<>();
        for (int i = 0; i < dates.size(); i++) {
            days.add(new Day(i + 1, dates.get(i), List.of()));
        }
        return new DraftContent(0, days);
    }

    public List<Item> allItems() {
        return days.stream().flatMap(day -> day.items().stream()).toList();
    }

    public int blindPriceSum() {
        return allItems().stream().filter(Item::blind).mapToInt(Item::price).sum();
    }

    /** 전체 열기 가격을 가린 칸 가격 합계 이하로 맞춘 작업본. 이미 이하면 그대로다. */
    public DraftContent withFullPriceCapped() {
        int cap = blindPriceSum();
        return fullPrice > cap ? new DraftContent(cap, days, notice) : this;
    }

    public record Day(int day, LocalDate date, List<Item> items) {

        public Day {
            items = List.copyOf(items);
        }
    }

    public record Item(
            String id,
            SlotSource source,
            Long libraryPlaceId,
            Place place,
            Set<ClosedDay> closedDays,
            boolean operatingInfoConfirmed,
            LocalDateTime closedDaysCheckedAt,
            String time,
            String meal,
            String memo,
            boolean blind,
            boolean ownerRecommended,
            int price,
            String hint,
            String response,
            /** 요일별 영업 시간. LIBRARY는 장소함 값, KAKAO_DIRECT는 플래너가 칸에 적은 값. 없는 요일은 모름. */
            Map<ClosedDay, Hours> openingHours
    ) {

        public Item {
            closedDays = closedDays == null || closedDays.isEmpty()
                    ? Set.of()
                    : Collections.unmodifiableSet(EnumSet.copyOf(closedDays));
            // 이 필드 전에 저장한 작업본 JSON에는 값이 없다(null → 모름).
            openingHours = openingHours == null || openingHours.isEmpty()
                    ? Map.of()
                    : Collections.unmodifiableMap(new EnumMap<>(openingHours));
        }

        public Item(String id, SlotSource source, Long libraryPlaceId, Place place, Set<ClosedDay> closedDays,
                boolean operatingInfoConfirmed, LocalDateTime closedDaysCheckedAt, String time, String meal,
                String memo, boolean blind, boolean ownerRecommended, int price, String hint, String response) {
            this(id, source, libraryPlaceId, place, closedDays, operatingInfoConfirmed, closedDaysCheckedAt, time,
                    meal, memo, blind, ownerRecommended, price, hint, response, Map.of());
        }

        public Map<ClosedDay, OpeningHours> hours() {
            Map<ClosedDay, OpeningHours> hours = new EnumMap<>(ClosedDay.class);
            openingHours.forEach((day, value) -> hours.put(day, OpeningHours.of(value.open(), value.close())));
            return hours;
        }
    }

    /** 작업본 JSON에 저장하는 영업 시간 한 요일. HH:mm. */
    public record Hours(String open, String close) {

        public static Map<ClosedDay, Hours> from(Map<ClosedDay, OpeningHours> hours) {
            Map<ClosedDay, Hours> values = new EnumMap<>(ClosedDay.class);
            hours.forEach((day, value) -> values.put(day, new Hours(value.open().toString(), value.close().toString())));
            return values;
        }
    }

    public record Place(
            String kakaoPlaceId,
            String name,
            PlaceCategory category,
            String phone,
            String addressName,
            String roadAddressName,
            BigDecimal longitude,
            BigDecimal latitude,
            String placeUrl
    ) {
    }
}
