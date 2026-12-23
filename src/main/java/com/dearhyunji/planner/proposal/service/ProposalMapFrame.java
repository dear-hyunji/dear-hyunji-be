package com.dearhyunji.planner.proposal.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import com.dearhyunji.planner.proposal.domain.ProposalSlot;
import com.dearhyunji.planner.proposal.dto.ProposalDetailResponse.MapPos;

/**
 * 받은 제안서 칸 좌표를 지도 10~90 범위로 옮긴다. 북쪽이 위(y가 작음)다. 상세 mapPos와 목록 routePreview가 같이 쓴다.
 * 범위는 열린 칸 좌표로만 잡는다. 잠긴 칸까지 넣으면 열린 칸의 실제 좌표와 정확한 위치로 범위를 역산할 수 있고,
 * 잠긴 칸이 끝에 있으면 범위 끝값이 곧 그 칸 좌표가 된다. 잠긴 칸은 범위 밖이면 10·90에 붙이고 10 단위로 반올림한다.
 * 열린 칸이 한 축에서 퍼져 있지 않으면(0~1개, 같은 좌표) 그 축은 전체 칸으로 잡고 열린 칸도 반올림한다.
 * 범위는 제안서 전체 칸(모든 Day)으로 잡는다.
 */
record ProposalMapFrame(Axis lng, Axis lat) {

    static final int MAP_MIN = 10;
    static final int MAP_MAX = 90;
    static final int LOCKED_MAP_STEP = 10;

    static ProposalMapFrame of(List<ProposalSlot> slots, Set<Long> openIds) {
        List<ProposalSlot> open = slots.stream().filter(slot -> openIds.contains(slot.getId())).toList();
        return new ProposalMapFrame(Axis.of(open, slots, ProposalSlot::getLongitude),
                Axis.of(open, slots, ProposalSlot::getLatitude));
    }

    MapPos position(ProposalSlot slot, boolean open) {
        return new MapPos(lng.position(slot.getLongitude().doubleValue(), open, false),
                lat.position(slot.getLatitude().doubleValue(), open, true));
    }

    static int roundToStep(int value) {
        return Math.round(value / (float) LOCKED_MAP_STEP) * LOCKED_MAP_STEP;
    }

    /** @param exact 열린 칸으로 범위를 잡아 열린 칸은 정확한 위치를 줘도 되는지 */
    record Axis(double min, double max, boolean exact) {

        static Axis of(List<ProposalSlot> open, List<ProposalSlot> all,
                Function<ProposalSlot, BigDecimal> coordinate) {
            Axis byOpen = bounds(open, coordinate, true);
            return byOpen != null && byOpen.max - byOpen.min >= 1e-9 ? byOpen : bounds(all, coordinate, false);
        }

        private static Axis bounds(List<ProposalSlot> slots, Function<ProposalSlot, BigDecimal> coordinate,
                boolean exact) {
            if (slots.isEmpty()) {
                return null;
            }
            double min = Double.MAX_VALUE;
            double max = -Double.MAX_VALUE;
            for (ProposalSlot slot : slots) {
                double value = coordinate.apply(slot).doubleValue();
                min = Math.min(min, value);
                max = Math.max(max, value);
            }
            return new Axis(min, max, exact);
        }

        int position(double value, boolean open, boolean flip) {
            if (max - min < 1e-9) {
                return (MAP_MIN + MAP_MAX) / 2;
            }
            double ratio = Math.clamp((value - min) / (max - min), 0.0, 1.0);
            int scaled = (int) Math.round(MAP_MIN + (flip ? 1 - ratio : ratio) * (MAP_MAX - MAP_MIN));
            return open && exact ? scaled : roundToStep(scaled);
        }
    }
}
