package com.dearhyunji.planner.proposal.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Function;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.guest.proposal.service.port.UnlockReader;
import com.dearhyunji.guest.proposal.service.port.UnlockSummary;
import com.dearhyunji.guest.proposal.service.port.UnlockSummaryReader;
import com.dearhyunji.guest.proposal.service.port.UnlockedSlots;
import com.dearhyunji.guest.review.service.port.LatestReviewReader;
import com.dearhyunji.guest.triprequest.domain.Transport;
import com.dearhyunji.guest.triprequest.service.port.TripRequestReader;
import com.dearhyunji.guest.triprequest.service.port.TripRequestView;
import com.dearhyunji.planner.library.dto.PlaceCategoryValue;
import com.dearhyunji.planner.proposal.domain.Proposal;
import com.dearhyunji.planner.proposal.domain.ProposalRead;
import com.dearhyunji.planner.proposal.domain.ProposalSlot;
import com.dearhyunji.planner.proposal.domain.ProposalStatus;
import com.dearhyunji.planner.proposal.dto.ProposalDetailResponse;
import com.dearhyunji.planner.proposal.dto.ProposalDetailResponse.Badge;
import com.dearhyunji.planner.proposal.dto.ProposalDetailResponse.Day;
import com.dearhyunji.planner.proposal.dto.ProposalDetailResponse.MapPos;
import com.dearhyunji.planner.proposal.dto.ProposalDetailResponse.Place;
import com.dearhyunji.planner.proposal.dto.ProposalDetailResponse.Slot;
import com.dearhyunji.planner.proposal.repository.ProposalReadRepository;
import com.dearhyunji.planner.proposal.repository.ProposalRepository;
import com.dearhyunji.planner.proposal.repository.ProposalSlotRepository;
import com.dearhyunji.planner.proposal.service.assist.RouteEstimator;
import com.dearhyunji.planner.subscription.domain.PlanType;
import com.dearhyunji.planner.subscription.service.port.PlannerPlanReader;

/**
 * 여행자가 받은 제안서 상세(F-PRO-05). 의뢰서 주인만 본다.
 * 서버 마스킹: 이 여행자가 열지 않은 가린 칸은 장소(place)를 비우고 지도 위치도 10 단위 대략 위치로만 준다.
 * 잠긴 칸이 끼는 이동(legs)은 숨기고, 지도 범위는 열린 칸으로만 잡아 잠긴 칸 좌표를 역산할 수 없게 한다.
 * 상세를 처음 연 시각을 남겨 받은 제안서 목록의 안 읽음 표시를 끈다(읽기와 별도 트랜잭션, 중복은 무시).
 */
@Service
public class ReceivedProposalDetailService {

    static final int MAP_MIN = 10;
    static final int MAP_MAX = 90;
    static final int LOCKED_MAP_STEP = 10;
    /** 잠긴 칸이 끼는 이동. 앞뒤 열린 칸 좌표와 거리로 잠긴 칸 위치를 좁힐 수 있어 숨긴다. */
    static final String LOCKED_LEG = "열면 보여요";
    static final int LOCKED_LEG_STEP_MINUTES = 5;

    private final ProposalRepository proposalRepository;
    private final ProposalSlotRepository slotRepository;
    private final ProposalReadRepository readRepository;
    private final ReceivedProposalAccess access;
    private final UnlockReader unlockReader;
    private final UnlockSummaryReader unlockSummaryReader;
    private final PlannerPlanReader plannerPlanReader;
    private final TripRequestReader tripRequestReader;
    private final LatestReviewReader latestReviewReader;
    private final TransactionTemplate readTransaction;
    private final TransactionTemplate writeTransaction;
    private final Clock clock;

    public ReceivedProposalDetailService(ProposalRepository proposalRepository,
            ProposalSlotRepository slotRepository,
            ProposalReadRepository readRepository,
            ReceivedProposalAccess access,
            UnlockReader unlockReader,
            UnlockSummaryReader unlockSummaryReader,
            PlannerPlanReader plannerPlanReader,
            TripRequestReader tripRequestReader,
            LatestReviewReader latestReviewReader,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this.proposalRepository = proposalRepository;
        this.slotRepository = slotRepository;
        this.readRepository = readRepository;
        this.access = access;
        this.unlockReader = unlockReader;
        this.unlockSummaryReader = unlockSummaryReader;
        this.plannerPlanReader = plannerPlanReader;
        this.tripRequestReader = tripRequestReader;
        this.latestReviewReader = latestReviewReader;
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setReadOnly(true);
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /** 없거나 임시저장인 제안서는 404 NOT_FOUND, 남의 의뢰서 제안서는 403 FORBIDDEN, 설정 전 409 SETUP_REQUIRED. */
    public ProposalDetailResponse detail(long accountId, long proposalId) {
        long guestProfileId = access.guestProfileId(accountId);
        ProposalDetailResponse response = readTransaction.execute(status -> read(guestProfileId, proposalId));
        markRead(guestProfileId, proposalId);
        return response;
    }

    private ProposalDetailResponse read(long guestProfileId, long proposalId) {
        Proposal proposal = proposalRepository.findById(proposalId)
                .filter(found -> found.getStatus() != ProposalStatus.DRAFT)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        access.requireOwner(guestProfileId, proposal.getTripRequestId());

        UnlockedSlots unlocked = unlockReader.getUnlockedSlots(guestProfileId, proposalId);
        UnlockSummary summary = unlockSummaryReader.summarizeUnlocks(guestProfileId, List.of(proposalId))
                .getOrDefault(proposalId, UnlockSummary.NONE);
        int fullPriceNow = summary.fullPriceNow(proposal.getFullPrice());
        boolean premium = plannerPlanReader.currentPlans(List.of(proposal.getPlannerId()))
                .getOrDefault(proposal.getPlannerId(), PlanType.BASIC) != PlanType.BASIC;
        Set<Transport> excluded = tripRequestReader.findForProposal(proposal.getTripRequestId(), proposal.getRegionId())
                .map(TripRequestView::excludedTransports)
                .orElse(Set.of());

        List<ProposalSlot> slots = slotRepository.findByProposalIdOrderByDayNoAscSortOrderAsc(proposalId);
        Set<Long> openIds = new HashSet<>();
        for (ProposalSlot slot : slots) {
            if (!slot.isBlind() || unlocked.isUnlocked(slot.getId())) {
                openIds.add(slot.getId());
            }
        }
        MapFrame frame = MapFrame.of(slots, openIds);
        Map<Integer, List<ProposalSlot>> byDay = new LinkedHashMap<>();
        slots.forEach(slot -> byDay.computeIfAbsent(slot.getDayNo(), day -> new ArrayList<>()).add(slot));

        int lockedCount = 0;
        List<Day> days = new ArrayList<>();
        for (List<ProposalSlot> daySlots : byDay.values()) {
            List<Slot> responses = new ArrayList<>();
            for (ProposalSlot slot : daySlots) {
                boolean open = openIds.contains(slot.getId());
                if (!open) {
                    lockedCount++;
                }
                responses.add(slot(slot, open, fullPriceNow, frame));
            }
            List<RouteEstimator.Stop> stops = daySlots.stream()
                    .map(slot -> new RouteEstimator.Stop(slot.getLatitude(), slot.getLongitude()))
                    .toList();
            List<String> legs = new ArrayList<>(RouteEstimator.legs(stops, excluded));
            for (int i = 0; i < legs.size(); i++) {
                if (!openIds.contains(daySlots.get(i).getId()) || !openIds.contains(daySlots.get(i + 1).getId())) {
                    legs.set(i, lockedLeg(RouteEstimator.minutes(stops.get(i), stops.get(i + 1), excluded)));
                }
            }
            ProposalSlot first = daySlots.getFirst();
            days.add(new Day(first.getDayNo(), first.getVisitDate().toString(), responses, legs));
        }

        ProposalDetailResponse.Review review = latestReviewReader.findLatestReview(proposal.getPlannerId())
                .map(quote -> new ProposalDetailResponse.Review(quote.text(), quote.meta()))
                .orElse(null);

        return new ProposalDetailResponse(
                String.valueOf(proposal.getId()),
                String.valueOf(proposal.getTripRequestId()),
                access.plannerLabel(proposal.getRegionId()),
                premium,
                review,
                days,
                proposal.getFullPrice(),
                fullPriceNow,
                lockedCount);
    }

    private static Slot slot(ProposalSlot slot, boolean open, int fullPriceNow, MapFrame frame) {
        String category = PlaceCategoryValue.from(slot.getCategory());
        Place place = open
                ? new Place(slot.getName(), category, slot.getAddressName(), slot.getRoadAddressName(),
                        slot.getLatitude().doubleValue(), slot.getLongitude().doubleValue(), slot.getPhone(),
                        slot.getPlaceUrl(), slot.getNote())
                : null;
        MapPos position = frame.position(slot, open);
        return new Slot(
                String.valueOf(slot.getId()),
                slot.getSortOrder(),
                slot.getVisitTime(),
                slot.getMeal(),
                category,
                new Badge(slot.getBadgeKind().name(), slot.getBadgeSource().name()),
                slot.isOwnerRecommended(),
                slot.isBlind(),
                open ? 0 : Math.min(slot.getPrice(), fullPriceNow),
                slot.isBlind() ? slot.getHint() : null,
                open,
                place,
                position);
    }

    /**
     * 잠긴 칸이 끼는 이동은 거리·수단을 빼고 5분 단위로 반올림한 시간만 보인다(QA 1222). 여행자가 앞뒤 칸 시각과 견주어
     * 여유를 판단할 수 있게 하되, 정확한 거리로 잠긴 칸 위치를 좁히지 못하게 한다. 시간을 못 정하면 "열면 보여요".
     */
    static String lockedLeg(OptionalInt minutes) {
        if (minutes.isEmpty()) {
            return LOCKED_LEG;
        }
        int rounded = Math.max(LOCKED_LEG_STEP_MINUTES,
                Math.round(minutes.getAsInt() / (float) LOCKED_LEG_STEP_MINUTES) * LOCKED_LEG_STEP_MINUTES);
        return "이동 약 " + RouteEstimator.duration(rounded);
    }

    static int roundToStep(int value) {
        return Math.round(value / (float) LOCKED_MAP_STEP) * LOCKED_MAP_STEP;
    }

    private void markRead(long guestProfileId, long proposalId) {
        try {
            writeTransaction.executeWithoutResult(status -> {
                if (!readRepository.existsById(new ProposalRead.Key(guestProfileId, proposalId))) {
                    readRepository.saveAndFlush(ProposalRead.of(guestProfileId, proposalId, LocalDateTime.now(clock)));
                }
            });
        } catch (DataIntegrityViolationException alreadyRead) {
            // 같은 여행자가 동시에 두 번 열면 먼저 남긴 기록이 이긴다.
        }
    }

    /**
     * 칸 좌표를 지도 10~90 범위로 옮긴다. 북쪽이 위(y가 작음)다.
     * 범위는 열린 칸 좌표로만 잡는다. 잠긴 칸까지 넣으면 열린 칸의 실제 좌표와 정확한 위치로 범위를 역산할 수 있고,
     * 잠긴 칸이 끝에 있으면 범위 끝값이 곧 그 칸 좌표가 된다. 잠긴 칸은 범위 밖이면 10·90에 붙이고 10 단위로 반올림한다.
     * 열린 칸이 한 축에서 퍼져 있지 않으면(0~1개, 같은 좌표) 그 축은 전체 칸으로 잡고 열린 칸도 반올림한다.
     */
    record MapFrame(Axis lng, Axis lat) {

        static MapFrame of(List<ProposalSlot> slots, Set<Long> openIds) {
            List<ProposalSlot> open = slots.stream().filter(slot -> openIds.contains(slot.getId())).toList();
            return new MapFrame(Axis.of(open, slots, ProposalSlot::getLongitude),
                    Axis.of(open, slots, ProposalSlot::getLatitude));
        }

        MapPos position(ProposalSlot slot, boolean open) {
            return new MapPos(lng.position(slot.getLongitude().doubleValue(), open, false),
                    lat.position(slot.getLatitude().doubleValue(), open, true));
        }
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
