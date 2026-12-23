package com.dearhyunji.planner.proposal.service.draft;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.dearhyunji.planner.proposal.domain.DraftContent;
import com.dearhyunji.planner.proposal.domain.SlotSource;

class DraftCarryOverTest {

    private static final LocalDate BASE = LocalDate.of(2027, 1, 4);

    @Test
    void 날이_줄어_칸을_버리면_전체_열기_가격을_가린_칸_합계로_맞춘다() {
        List<DraftContent.Item> first = new ArrayList<>();
        for (int i = 0; i < DraftAssembler.MAX_ITEMS_PER_DAY; i++) {
            first.add(item("a" + i, false, 0));
        }
        DraftContent previous = new DraftContent(15, List.of(
                new DraftContent.Day(1, BASE, first),
                new DraftContent.Day(2, BASE.plusDays(1), List.of(item("b1", true, 5), item("b2", true, 5))),
                new DraftContent.Day(3, BASE.plusDays(2), List.of(item("c1", true, 5)))), null);

        DraftContent carried = DraftCarryOver.carry(previous, List.of(BASE, BASE.plusDays(1)));

        // Day 2: b1, b2 + 넘어온 c1 = 3곳(12곳 이하라 그대로). Day 1은 그대로.
        assertThat(carried.days().get(1).items()).hasSize(3);
        assertThat(carried.fullPrice()).isEqualTo(15);

        DraftContent oneDay = DraftCarryOver.carry(previous, List.of(BASE));
        // Day 1이 이미 12곳이라 b1, b2, c1이 모두 잘린다. 가린 칸이 없으니 가격은 맞추지 않는다.
        assertThat(oneDay.days().getFirst().items()).hasSize(DraftAssembler.MAX_ITEMS_PER_DAY);
        assertThat(oneDay.notice()).contains("장소 3곳은 옮기지 못했어요");

        List<DraftContent.Item> mixed = new ArrayList<>(first.subList(0, DraftAssembler.MAX_ITEMS_PER_DAY - 1));
        mixed.add(item("blind", true, 5));
        DraftContent withBlind = new DraftContent(15, List.of(
                new DraftContent.Day(1, BASE, mixed),
                new DraftContent.Day(2, BASE.plusDays(1), List.of(item("b1", true, 5), item("b2", true, 5)))), null);
        DraftContent capped = DraftCarryOver.carry(withBlind, List.of(BASE));
        assertThat(capped.blindPriceSum()).isEqualTo(5);
        assertThat(capped.fullPrice()).isEqualTo(5);
    }

    @Test
    void 내_날짜가_그대로면_플래너가_아직_못_본_안내를_지우지_않는다() {
        DraftContent previous = new DraftContent(0, List.of(
                new DraftContent.Day(1, BASE, List.of(item("a", false, 0)))), "지난 안내");

        DraftContent carried = DraftCarryOver.carry(previous, List.of(BASE));

        assertThat(carried.notice()).isEqualTo("지난 안내");
        assertThat(carried.days().getFirst().items()).hasSize(1);
    }

    @Test
    void 날이_없는_작업본이어도_예외_없이_새_날짜의_빈_작업본이_된다() {
        DraftContent previous = new DraftContent(0, List.of(), null);

        DraftContent carried = DraftCarryOver.carry(previous, List.of(BASE, BASE.plusDays(1)));

        assertThat(carried.days()).hasSize(2);
        assertThat(carried.days()).allMatch(day -> day.items().isEmpty());
    }

    private static DraftContent.Item item(String id, boolean blind, int price) {
        return new DraftContent.Item(id, SlotSource.KAKAO_DIRECT, null, null, null, false, null,
                "10:00", null, null, blind, false, price, null, null, null);
    }
}
