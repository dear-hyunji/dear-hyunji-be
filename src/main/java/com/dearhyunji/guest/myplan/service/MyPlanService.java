package com.dearhyunji.guest.myplan.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.common.security.SecurityErrorCode;
import com.dearhyunji.guest.myplan.domain.MyPlan;
import com.dearhyunji.guest.myplan.domain.MyPlanErrorCode;
import com.dearhyunji.guest.myplan.domain.MyPlanItem;
import com.dearhyunji.guest.myplan.domain.MyPlanOptimizeUse;
import com.dearhyunji.guest.myplan.dto.MyPlanCandidateResponse;
import com.dearhyunji.guest.myplan.dto.MyPlanDayResponse;
import com.dearhyunji.guest.myplan.dto.MyPlanResponse;
import com.dearhyunji.guest.myplan.dto.MyPlanSaveRequest;
import com.dearhyunji.guest.myplan.dto.MyPlanVisit;
import com.dearhyunji.guest.myplan.repository.MyPlanOptimizeUseRepository;
import com.dearhyunji.guest.myplan.repository.MyPlanRepository;
import com.dearhyunji.guest.profile.domain.GuestProfileErrorCode;
import com.dearhyunji.guest.profile.service.port.GuestProfileReader;
import com.dearhyunji.guest.profile.service.port.GuestProfileSnapshot;
import com.dearhyunji.guest.triprequest.domain.TripRequest;
import com.dearhyunji.guest.triprequest.domain.TripRequestRegion;
import com.dearhyunji.guest.triprequest.repository.TripRequestRepository;
import com.dearhyunji.planner.library.dto.PlaceCategoryValue;
import com.dearhyunji.region.service.port.RegionReader;

@Service
public class MyPlanService {

    static final int MAX_SLOTS_PER_DAY = 20;
    static final int MAX_VISITS_PER_PLACE = 3;
    private static final Pattern VISIT_TIME = Pattern.compile("([01]\\d|2[0-3]):[0-5]\\d");
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private final MyPlanRepository myPlanRepository;
    private final MyPlanOptimizeUseRepository optimizeUseRepository;
    private final TripRequestRepository tripRequestRepository;
    private final GuestProfileReader guestProfileReader;
    private final MyPlanCandidateLoader candidateLoader;
    private final RegionReader regionReader;
    private final TransactionTemplate writeTransaction;
    private final Clock clock;

    public MyPlanService(MyPlanRepository myPlanRepository,
            MyPlanOptimizeUseRepository optimizeUseRepository,
            TripRequestRepository tripRequestRepository,
            GuestProfileReader guestProfileReader,
            MyPlanCandidateLoader candidateLoader,
            RegionReader regionReader,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this.myPlanRepository = myPlanRepository;
        this.optimizeUseRepository = optimizeUseRepository;
        this.tripRequestRepository = tripRequestRepository;
        this.guestProfileReader = guestProfileReader;
        this.candidateLoader = candidateLoader;
        this.regionReader = regionReader;
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public MyPlanResponse myPlan(long accountId, long tripRequestId) {
        long guestProfileId = guestProfileId(accountId);
        TripRequest request = ownedRequest(guestProfileId, tripRequestId);
        MyPlanCandidates candidates = candidateLoader.load(guestProfileId, request);
        List<MyPlanItem> items = myPlanRepository.findByGuestProfileIdAndTripRequestId(guestProfileId, tripRequestId)
                .map(MyPlan::getItems)
                .orElse(List.of());
        return response(request, candidates, items);
    }

    public MyPlanResponse save(long accountId, long tripRequestId, MyPlanSaveRequest body) {
        long guestProfileId = guestProfileId(accountId);
        try {
            return writeTransaction.execute(status -> saveLocked(guestProfileId, tripRequestId, body));
        } catch (DataIntegrityViolationException firstPlanRaced) {
            return writeTransaction.execute(status -> saveLocked(guestProfileId, tripRequestId, body));
        }
    }

    private MyPlanResponse saveLocked(long guestProfileId, long tripRequestId, MyPlanSaveRequest body) {
        TripRequest request = ownedRequest(guestProfileId, tripRequestId);
        MyPlanCandidates candidates = candidateLoader.load(guestProfileId, request);
        List<MyPlanItem> items = items(body, MyPlanCandidateLoader.days(request), candidates);
        LocalDateTime now = LocalDateTime.now(clock);
        MyPlan plan = myPlanRepository.findForUpdate(guestProfileId, tripRequestId)
                .orElseGet(() -> myPlanRepository.saveAndFlush(MyPlan.start(guestProfileId, tripRequestId, now)));
        plan.replace(items, now);
        myPlanRepository.flush();
        return response(request, candidates, plan.getItems());
    }

    record Visit(long slotId, LocalTime time) {
    }

    private static List<MyPlanItem> items(MyPlanSaveRequest body, long days, MyPlanCandidates candidates) {
        if (body == null || (body.visits() == null && body.selected() == null)) {
            throw new ApiException(MyPlanErrorCode.INVALID_MY_PLAN);
        }
        Map<Integer, List<Visit>> byDay = body.visits() != null ? visitsByDay(body.visits()) : legacyVisits(body);
        List<MyPlanItem> items = new ArrayList<>();
        for (Map.Entry<Integer, List<Visit>> entry : byDay.entrySet()) {
            Integer day = entry.getKey();
            List<Visit> visits = entry.getValue();
            if (day == null || day < 1 || day > days) {
                throw new ApiException(MyPlanErrorCode.INVALID_MY_PLAN);
            }
            List<Long> ids = visits.stream().map(Visit::slotId).toList();
            requireVisitRules(ids, true);
            candidates.requireSelectable(ids);
            for (int i = 0; i < visits.size(); i++) {
                items.add(new MyPlanItem(day, i + 1, visits.get(i).slotId(), visits.get(i).time()));
            }
        }
        return items;
    }

    private static Map<Integer, List<Visit>> visitsByDay(Map<Integer, List<MyPlanVisit>> raw) {
        Map<Integer, List<Visit>> byDay = new LinkedHashMap<>();
        raw.forEach((day, visits) -> byDay.put(day, visits(visits)));
        return byDay;
    }

    static List<Visit> visits(List<MyPlanVisit> raw) {
        if (raw == null) {
            throw new ApiException(MyPlanErrorCode.INVALID_MY_PLAN);
        }
        return raw.stream()
                .map(visit -> {
                    if (visit == null) {
                        throw new ApiException(MyPlanErrorCode.INVALID_MY_PLAN);
                    }
                    return new Visit(parseSlotId(visit.slotId()), visit.time() == null ? null : time(visit.time()));
                })
                .toList();
    }

    // 예전 모양: 같은 칸은 한 번만, times는 칸별.
    private static Map<Integer, List<Visit>> legacyVisits(MyPlanSaveRequest body) {
        Set<Long> seen = new HashSet<>();
        Map<Integer, List<Long>> ids = new LinkedHashMap<>();
        for (Map.Entry<Integer, List<String>> entry : body.selected().entrySet()) {
            if (entry.getValue() == null) {
                throw new ApiException(MyPlanErrorCode.INVALID_MY_PLAN);
            }
            List<Long> day = entry.getValue().stream().map(MyPlanService::parseSlotId).toList();
            if (!day.stream().allMatch(seen::add)) {
                throw new ApiException(MyPlanErrorCode.INVALID_MY_PLAN);
            }
            ids.put(entry.getKey(), day);
        }
        Map<Long, LocalTime> times = visitTimes(body.times(), seen);
        Map<Integer, List<Visit>> byDay = new LinkedHashMap<>();
        ids.forEach((day, slots) -> byDay.put(day,
                slots.stream().map(slotId -> new Visit(slotId, times.get(slotId))).toList()));
        return byDay;
    }

    /** 하루 20번, 같은 칸은 3번까지. adjacent가 참이면 같은 칸이 바로 연달아 오는 것도 막는다. */
    static void requireVisitRules(List<Long> ids, boolean adjacent) {
        if (ids.size() > MAX_SLOTS_PER_DAY) {
            throw new ApiException(MyPlanErrorCode.INVALID_MY_PLAN);
        }
        Map<Long, Integer> counts = new HashMap<>();
        for (int i = 0; i < ids.size(); i++) {
            if (counts.merge(ids.get(i), 1, Integer::sum) > MAX_VISITS_PER_PLACE
                    || (adjacent && i > 0 && ids.get(i).equals(ids.get(i - 1)))) {
                throw new ApiException(MyPlanErrorCode.INVALID_MY_PLAN);
            }
        }
    }

    static LocalTime time(String value) {
        if (value == null || !VISIT_TIME.matcher(value).matches()) {
            throw new ApiException(MyPlanErrorCode.INVALID_MY_PLAN);
        }
        return LocalTime.parse(value);
    }

    static Map<Long, LocalTime> visitTimes(Map<String, String> raw, Set<Long> selected) {
        if (raw == null) {
            return Map.of();
        }
        Map<Long, LocalTime> times = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : raw.entrySet()) {
            long slotId = parseSlotId(entry.getKey());
            if (!selected.contains(slotId)) {
                throw new ApiException(MyPlanErrorCode.INVALID_MY_PLAN);
            }
            times.put(slotId, time(entry.getValue()));
        }
        return times;
    }

    static long parseSlotId(String raw) {
        if (raw == null) {
            throw new ApiException(MyPlanErrorCode.INVALID_MY_PLAN);
        }
        try {
            return Long.parseLong(raw.strip());
        } catch (NumberFormatException e) {
            throw new ApiException(MyPlanErrorCode.INVALID_MY_PLAN);
        }
    }

    private MyPlanResponse response(TripRequest request, MyPlanCandidates candidates, List<MyPlanItem> items) {
        long days = MyPlanCandidateLoader.days(request);
        List<MyPlanDayResponse> dayRows = new ArrayList<>();
        Map<Integer, List<String>> selected = new LinkedHashMap<>();
        for (int day = 1; day <= days; day++) {
            dayRows.add(new MyPlanDayResponse(day, request.getStartDate().plusDays(day - 1L)));
            selected.put(day, new ArrayList<>());
        }
        Map<String, String> times = new LinkedHashMap<>();
        Map<Integer, List<MyPlanVisit>> visits = new LinkedHashMap<>();
        selected.keySet().forEach(day -> visits.put(day, new ArrayList<>()));
        items.stream()
                .filter(item -> candidates.isSelectable(item.getSlotId()) && selected.containsKey(item.getDayNo()))
                .forEach(item -> {
                    String slotId = String.valueOf(item.getSlotId());
                    String time = item.getVisitTime() == null ? null : HH_MM.format(item.getVisitTime());
                    selected.get(item.getDayNo()).add(slotId);
                    visits.get(item.getDayNo()).add(new MyPlanVisit(slotId, time));
                    if (time != null) {
                        times.putIfAbsent(slotId, time);
                    }
                });
        List<MyPlanCandidateResponse> rows = candidates.all().stream()
                .map(MyPlanService::candidate)
                .toList();
        long used = optimizeUseRepository.countByGuestProfileIdAndTripRequestIdAndCountedTrue(request.getGuestProfileId(),
                request.getId());
        return new MyPlanResponse(String.valueOf(request.getId()), title(request), dayRows, rows, selected, times, visits,
                MyPlanOptimizeUse.freeLeft(used));
    }

    private static MyPlanCandidateResponse candidate(MyPlanCandidates.Candidate candidate) {
        var slot = candidate.slot();
        boolean open = candidate.selectable();
        return new MyPlanCandidateResponse(String.valueOf(slot.slotId()), String.valueOf(slot.proposalId()),
                candidate.day(), slot.time(), PlaceCategoryValue.from(slot.category()), candidate.plannerLabel(),
                open ? slot.name() : null, open ? null : slot.hint(), open,
                open ? slot.kakaoPlaceId() : null, open ? slot.note() : null);
    }

    private String title(TripRequest request) {
        String zones = request.getRegions().stream()
                .sorted(Comparator.comparingInt(TripRequestRegion::getVisitOrder))
                .map(region -> regionReader.getRegion(region.getRegionId()).name())
                .collect(Collectors.joining(" → "));
        return zones + " · " + request.getStartDate() + " ~ " + request.getEndDate();
    }

    TripRequest ownedRequest(long guestProfileId, long tripRequestId) {
        TripRequest request = tripRequestRepository.findById(tripRequestId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        if (!request.isOwnedBy(guestProfileId)) {
            throw new ApiException(SecurityErrorCode.FORBIDDEN);
        }
        return request;
    }

    long guestProfileId(long accountId) {
        return guestProfileReader.findByAccountId(accountId)
                .map(GuestProfileSnapshot::guestProfileId)
                .orElseThrow(() -> new ApiException(GuestProfileErrorCode.SETUP_REQUIRED));
    }
}
