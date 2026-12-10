package com.dearhyunji.planner.proposal.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.guest.proposal.service.port.UnlockReader;
import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;
import com.dearhyunji.guest.triprequest.service.port.TripRequestReader;
import com.dearhyunji.guest.triprequest.service.port.TripRequestView;
import com.dearhyunji.planner.proposal.domain.Proposal;
import com.dearhyunji.planner.proposal.domain.ProposalStatus;
import com.dearhyunji.planner.proposal.dto.MyProposalRowResponse;
import com.dearhyunji.planner.proposal.repository.ProposalRepository;
import com.dearhyunji.region.service.port.RegionReader;

@Service
public class ProposalQueryService {

    private final ProposalRepository proposalRepository;
    private final TripRequestReader tripRequestReader;
    private final RegionReader regionReader;
    private final UnlockReader unlockReader;
    private final Clock clock;

    public ProposalQueryService(ProposalRepository proposalRepository,
            TripRequestReader tripRequestReader,
            RegionReader regionReader,
            UnlockReader unlockReader,
            Clock clock) {
        this.proposalRepository = proposalRepository;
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
