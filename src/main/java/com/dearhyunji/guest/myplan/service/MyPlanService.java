package com.dearhyunji.guest.myplan.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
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
import com.dearhyunji.guest.myplan.dto.MyPlanCandidateResponse;
import com.dearhyunji.guest.myplan.dto.MyPlanDayResponse;
import com.dearhyunji.guest.myplan.dto.MyPlanResponse;
import com.dearhyunji.guest.myplan.dto.MyPlanSaveRequest;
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
    private static final Pattern VISIT_TIME = Pattern.compile("([01]\\d|2[0-3]):[0-5]\\d");
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private final MyPlanRepository myPlanRepository;
    private final TripRequestRepository tripRequestRepository;
    private final GuestProfileReader guestProfileReader;
    private final MyPlanCandidateLoader candidateLoader;
    private final RegionReader regionReader;
    private final TransactionTemplate writeTransaction;
    private final Clock clock;

    public MyPlanService(MyPlanRepository myPlanRepository,
            TripRequestRepository tripRequestRepository,
            GuestProfileReader guestProfileReader,
            MyPlanCandidateLoader candidateLoader,
            RegionReader regionReader,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this.myPlanRepository = myPlanRepository;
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

    private static List<MyPlanItem> items(MyPlanSaveRequest body, long days, MyPlanCandidates candidates) {
        if (body == null || body.selected() == null) {
            throw new ApiException(MyPlanErrorCode.INVALID_MY_PLAN);
        }
        Set<Long> seen = new HashSet<>();
        List<MyPlanItem> items = new ArrayList<>();
        for (Map.Entry<Integer, List<String>> entry : body.selected().entrySet()) {
            Integer day = entry.getKey();
            List<String> slotIds = entry.getValue();
            if (day == null || day < 1 || day > days || slotIds == null || slotIds.size() > MAX_SLOTS_PER_DAY) {
                throw new ApiException(MyPlanErrorCode.INVALID_MY_PLAN);
            }
            List<Long> ids = slotIds.stream().map(MyPlanService::parseSlotId).toList();
            if (!ids.stream().allMatch(seen::add)) {
                throw new ApiException(MyPlanErrorCode.INVALID_MY_PLAN);
            }
            candidates.requireSelectable(ids);
            for (int i = 0; i < ids.size(); i++) {
                items.add(new MyPlanItem(day, i + 1, ids.get(i), null));
            }
        }
        Map<Long, LocalTime> times = visitTimes(body.times(), seen);
        return items.stream()
                .map(item -> new MyPlanItem(item.getDayNo(), item.getSortOrder(), item.getSlotId(),
                        times.get(item.getSlotId())))
                .toList();
    }

    static Map<Long, LocalTime> visitTimes(Map<String, String> raw, Set<Long> selected) {
        if (raw == null) {
            return Map.of();
        }
        Map<Long, LocalTime> times = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : raw.entrySet()) {
            long slotId = parseSlotId(entry.getKey());
            String value = entry.getValue();
            if (!selected.contains(slotId) || value == null || !VISIT_TIME.matcher(value).matches()) {
                throw new ApiException(MyPlanErrorCode.INVALID_MY_PLAN);
            }
            times.put(slotId, LocalTime.parse(value));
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
        items.stream()
                .filter(item -> candidates.isSelectable(item.getSlotId()) && selected.containsKey(item.getDayNo()))
                .forEach(item -> {
                    String slotId = String.valueOf(item.getSlotId());
                    selected.get(item.getDayNo()).add(slotId);
                    if (item.getVisitTime() != null) {
                        times.put(slotId, HH_MM.format(item.getVisitTime()));
                    }
                });
        List<MyPlanCandidateResponse> rows = candidates.all().stream()
                .map(MyPlanService::candidate)
                .toList();
        return new MyPlanResponse(String.valueOf(request.getId()), title(request), dayRows, rows, selected, times);
    }

    private static MyPlanCandidateResponse candidate(MyPlanCandidates.Candidate candidate) {
        var slot = candidate.slot();
        boolean open = candidate.selectable();
        return new MyPlanCandidateResponse(String.valueOf(slot.slotId()), String.valueOf(slot.proposalId()),
                candidate.day(), slot.time(), PlaceCategoryValue.from(slot.category()), candidate.plannerLabel(),
                open ? slot.name() : null, open ? null : slot.hint(), open);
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
