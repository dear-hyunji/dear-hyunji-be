package com.dearhyunji.planner.proposal.service.draft;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import com.dearhyunji.planner.proposal.domain.DraftContent;

/**
 * 여행자가 의뢰서를 고쳤을 때 플래너 작업본을 새 날짜로 옮긴다(QA-UX-01).
 * Day 순서대로 옮긴다(Day 1은 새 Day 1). 날이 줄면 남는 날의 칸은 마지막 날 끝에 붙이고,
 * 하루 {@value DraftAssembler#MAX_ITEMS_PER_DAY}곳을 넘는 칸은 옮기지 못한다. 휴무·영업 시간은 제출 검증이 새 날짜로 다시 본다.
 */
public final class DraftCarryOver {

    private static final DateTimeFormatter LABEL = DateTimeFormatter.ofPattern("M월 d일");

    private DraftCarryOver() {
    }

    public static DraftContent carry(DraftContent previous, List<LocalDate> dates) {
        List<DraftContent.Day> oldDays = previous.days();
        if (oldDays.isEmpty() || dates.isEmpty()) {
            // 비정상 작업본이어도 여행자 의뢰서 수정이 실패하지 않게 빈 작업본으로 둔다.
            return new DraftContent(previous.fullPrice(), DraftContent.empty(dates).days(), null);
        }
        List<List<DraftContent.Item>> items = new ArrayList<>();
        dates.forEach(date -> items.add(new ArrayList<>()));
        int moved = 0;
        int dropped = 0;
        for (int i = 0; i < oldDays.size(); i++) {
            boolean overflow = i >= dates.size();
            List<DraftContent.Item> target = items.get(Math.min(i, dates.size() - 1));
            for (DraftContent.Item item : oldDays.get(i).items()) {
                if (target.size() >= DraftAssembler.MAX_ITEMS_PER_DAY) {
                    dropped++;
                    continue;
                }
                target.add(item);
                if (overflow) {
                    moved++;
                }
            }
        }
        List<DraftContent.Day> days = new ArrayList<>();
        for (int i = 0; i < dates.size(); i++) {
            days.add(new DraftContent.Day(i + 1, dates.get(i), items.get(i)));
        }
        DraftContent carried = new DraftContent(previous.fullPrice(), days,
                notice(previous, dates, moved, dropped));
        // 칸을 버렸으면 전체 열기 가격이 가린 칸 합계보다 커질 수 있다. DraftAssembler와 같은 기준으로 맞춘다.
        return carried.blindPriceSum() > 0 ? carried.withFullPriceCapped() : carried;
    }

    private static String notice(DraftContent previous, List<LocalDate> dates, int moved, int dropped) {
        List<DraftContent.Day> oldDays = previous.days();
        boolean sameDates = oldDays.stream().map(DraftContent.Day::date).toList().equals(dates);
        boolean hadItems = oldDays.stream().anyMatch(day -> !day.items().isEmpty());
        if (sameDates) {
            // 다른 권역만 바뀌어 내 날짜는 그대로다. 플래너가 아직 저장하지 않아 남은 지난 안내는 그대로 둔다.
            return previous.notice();
        }
        StringBuilder notice = new StringBuilder("여행자가 여행 날짜를 ")
                .append(range(oldDays.getFirst().date(), oldDays.getLast().date())).append("에서 ")
                .append(range(dates.getFirst(), dates.getLast())).append("(으)로 바꿨어요.");
        if (hadItems) {
            notice.append(" 작업 중이던 장소는 Day 순서대로 새 날짜에 옮겨 두었어요. 요일이 바뀌었을 수 있으니 휴무·영업 시간을 다시 확인해 주세요.");
        }
        if (moved > 0) {
            notice.append(" 줄어든 날의 장소 ").append(moved).append("곳은 Day ").append(dates.size()).append(" 끝에 붙여 두었어요.");
        }
        if (dropped > 0) {
            notice.append(" 하루 ").append(DraftAssembler.MAX_ITEMS_PER_DAY).append("곳이 넘어 장소 ").append(dropped)
                    .append("곳은 옮기지 못했어요.");
        }
        return notice.toString();
    }

    private static String range(LocalDate start, LocalDate end) {
        return start.equals(end) ? LABEL.format(start) : LABEL.format(start) + "~" + LABEL.format(end);
    }
}
