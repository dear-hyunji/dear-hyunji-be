package com.dearhyunji.planner.proposal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.guest.proposal.service.port.UnlockReader;
import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;
import com.dearhyunji.guest.triprequest.service.port.TripRequestReader;
import com.dearhyunji.guest.triprequest.service.port.TripRequestView;
import com.dearhyunji.planner.proposal.domain.DraftContent;
import com.dearhyunji.planner.proposal.domain.Proposal;
import com.dearhyunji.planner.proposal.domain.ProposalSlot;
import com.dearhyunji.planner.proposal.domain.ProposalStatus;
import com.dearhyunji.planner.proposal.dto.MyProposalRowResponse;
import com.dearhyunji.planner.proposal.dto.ProposalDraftDto;
import com.dearhyunji.planner.proposal.repository.ProposalRepository;
import com.dearhyunji.planner.proposal.repository.ProposalSlotRepository;
import com.dearhyunji.planner.proposal.service.draft.DraftAssembler;
import com.dearhyunji.region.service.port.RegionReader;

@Service
public class ProposalQueryService {

    private final ProposalRepository proposalRepository;
    private final ProposalSlotRepository slotRepository;
    private final DraftAssembler draftAssembler;
    private final TripRequestReader tripRequestReader;
    private final RegionReader regionReader;
    private final UnlockReader unlockReader;
    private final Clock clock;

    public ProposalQueryService(ProposalRepository proposalRepository,
            ProposalSlotRepository slotRepository,
            DraftAssembler draftAssembler,
            TripRequestReader tripRequestReader,
            RegionReader regionReader,
            UnlockReader unlockReader,
            Clock clock) {
        this.proposalRepository = proposalRepository;
        this.slotRepository = slotRepository;
        this.draftAssembler = draftAssembler;
        this.tripRequestReader = tripRequestReader;
        this.regionReader = regionReader;
        this.unlockReader = unlockReader;
        this.clock = clock;
    }

    /**
     * 제출한 제안서 목록(임시저장 제외). 최근 제출 순.
     * 의뢰서 상태는 배치를 기다리지 않고 조회 시각으로 판단해, 마감 시각이 지났으면 더 고칠 수 없다고 보여 준다.
     */
    @Transactional(readOnly = true)
    public List<MyProposalRowResponse> myProposals(long plannerId) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Proposal> proposals = proposalRepository.findSubmittedByPlanner(plannerId);
        // 열람 수는 제안서마다 묻지 않고 한 번에 센다. 요청한 ID는 열람이 없어도 0으로 들어온다.
        Map<Long, Long> unlockCounts = unlockReader.countUnlocks(proposals.stream().map(Proposal::getId).toList());
        return rows(proposals, unlockCounts, now);
    }

    /**
     * 한 번도 제출하지 않은 작업본 목록. 최근 저장 순. 행 모양은 제출 목록과 같고 열람 수는 항상 0이다.
     * 이어 쓰기는 기존 작업본 조회(GET /draft?requestId=)로 연다.
     */
    @Transactional(readOnly = true)
    public List<MyProposalRowResponse> myDrafts(long plannerId) {
        return rows(proposalRepository.findDraftsByPlanner(plannerId), Map.of(), LocalDateTime.now(clock));
    }

    /**
     * 게스트에게 보이는 제출본을 작성 화면 모양으로 돌려준다(보기 전용, locked=true).
     * 작업본(draft_content)은 제출 뒤에도 고칠 수 있어 제출본과 다를 수 있으므로 제출 때 확정한 칸 행으로 만든다.
     * 내 제안서가 아니거나 한 번도 제출하지 않았으면 404다.
     */
    @Transactional(readOnly = true)
    public ProposalDraftDto submittedProposal(long plannerId, long proposalId) {
        Proposal proposal = proposalRepository.findById(proposalId)
                .filter(found -> found.getPlannerId() == plannerId)
                .filter(found -> found.getStatus() != ProposalStatus.DRAFT)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        TripRequestView view = tripRequestReader.findForProposal(proposal.getTripRequestId(), proposal.getRegionId())
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        List<ProposalSlot> slots = slotRepository.findByProposalIdOrderByDayNoAscSortOrderAsc(proposalId);
        return draftAssembler.toDto(proposal.getId(), proposal.getTripRequestId(),
                submittedContent(proposal.getFullPrice(), slots, view), true);
    }

    /** 칸이 없는 날도 의뢰서 권역 기간만큼 빈 Day로 채운다. 날짜는 칸에 저장된 방문일을 먼저 쓴다. */
    static DraftContent submittedContent(int fullPrice, List<ProposalSlot> slots, TripRequestView view) {
        TreeMap<Integer, List<DraftContent.Item>> itemsByDay = new TreeMap<>();
        TreeMap<Integer, LocalDate> dateByDay = new TreeMap<>();
        int dayCount = Math.toIntExact(view.regionEndDate().toEpochDay() - view.regionStartDate().toEpochDay()) + 1;
        for (int day = 1; day <= dayCount; day++) {
            itemsByDay.put(day, new ArrayList<>());
            dateByDay.put(day, view.regionStartDate().plusDays(day - 1L));
        }
        for (ProposalSlot slot : slots) {
            itemsByDay.computeIfAbsent(slot.getDayNo(), day -> new ArrayList<>()).add(item(slot));
            dateByDay.put(slot.getDayNo(), slot.getVisitDate());
        }
        List<DraftContent.Day> days = new ArrayList<>();
        itemsByDay.forEach((day, items) -> days.add(new DraftContent.Day(day, dateByDay.get(day), items)));
        return new DraftContent(fullPrice, days);
    }

    private static DraftContent.Item item(ProposalSlot slot) {
        DraftContent.Place place = new DraftContent.Place(slot.getKakaoPlaceId(), slot.getName(), slot.getCategory(),
                slot.getPhone(), slot.getAddressName(), slot.getRoadAddressName(), slot.getLongitude(),
                slot.getLatitude(), slot.getPlaceUrl());
        // 제출 때 프론트가 만든 칸 ID는 칸 행에 남지 않아 칸 행 ID를 쓴다.
        return new DraftContent.Item(String.valueOf(slot.getId()), slot.getSource(), slot.getLibraryPlaceId(), place,
                slot.getClosedDays(), slot.isOperatingInfoConfirmed(), slot.getClosedDaysCheckedAt(),
                slot.getVisitTime(), slot.getMeal(), slot.getNote(), slot.isBlind(), slot.isOwnerRecommended(),
                slot.getPrice(), slot.getHint(), slot.getResponse());
    }

    private List<MyProposalRowResponse> rows(List<Proposal> proposals, Map<Long, Long> unlockCounts,
            LocalDateTime now) {
        List<MyProposalRowResponse> rows = new ArrayList<>();
        for (Proposal proposal : proposals) {
            Optional<TripRequestView> found = tripRequestReader.findForProposal(
                    proposal.getTripRequestId(), proposal.getRegionId());
            if (found.isEmpty()) {
                continue;
            }
            TripRequestView view = found.get();
            String regionName = regionReader.getRegion(proposal.getRegionId()).name();
            rows.add(new MyProposalRowResponse(
                    String.valueOf(proposal.getId()),
                    String.valueOf(proposal.getTripRequestId()),
                    regionName + " · " + monthDay(view.regionStartDate()) + " ~ " + monthDay(view.regionEndDate()),
                    people(view.women(), view.men()),
                    requestStatusLabel(view, now),
                    Math.toIntExact(unlockCounts.getOrDefault(proposal.getId(), 0L)),
                    editState(proposal, view, now)));
        }
        return rows;
    }

    static String editState(Proposal proposal, TripRequestView view, LocalDateTime now) {
        if (proposal.getStatus() == ProposalStatus.LOCKED) {
            return "LOCKED_UNLOCKED";
        }
        if (proposal.getStatus() == ProposalStatus.EXPIRED || !acceptsProposal(view, now)) {
            return "LOCKED_EXPIRED";
        }
        return "EDITABLE";
    }

    private static boolean acceptsProposal(TripRequestView view, LocalDateTime now) {
        return view.status() == TripRequestStatus.OPEN && now.isBefore(view.autoCloseAt());
    }

    private static String requestStatusLabel(TripRequestView view, LocalDateTime now) {
        return switch (view.status()) {
            case OPEN -> acceptsProposal(view, now) ? "모집 중" : "마감";
            case CLOSED -> "마감";
            case TRAVELED -> "여행 완료";
            case ENDED -> "종료";
        };
    }

    private static String people(int women, int men) {
        List<String> parts = new ArrayList<>();
        if (women > 0) {
            parts.add("여성 " + women + "명");
        }
        if (men > 0) {
            parts.add("남성 " + men + "명");
        }
        return String.join(" · ", parts);
    }

    private static String monthDay(LocalDate date) {
        return date.getMonthValue() + "." + String.format("%02d", date.getDayOfMonth());
    }
}
