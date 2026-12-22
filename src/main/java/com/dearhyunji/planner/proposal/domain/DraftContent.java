package com.dearhyunji.planner.proposal.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.PlaceCategory;

/**
 * 플래너가 작업 중인 제안서 내용. proposals.draft_content에 JSON으로 저장한다.
 * 장소 정보는 저장 시점에 서버가 채운 값이며, 제출할 때 장소함을 다시 읽어 최신 snapshot으로 바꾼다.
 */
public record DraftContent(int fullPrice, List<Day> days) {

    public DraftContent {
        days = List.copyOf(days);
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
        return fullPrice > cap ? new DraftContent(cap, days) : this;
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
            String response
    ) {

        public Item {
            closedDays = closedDays == null || closedDays.isEmpty()
                    ? Set.of()
                    : Collections.unmodifiableSet(EnumSet.copyOf(closedDays));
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
