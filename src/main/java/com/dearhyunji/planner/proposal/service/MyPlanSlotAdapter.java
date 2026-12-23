package com.dearhyunji.planner.proposal.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.guest.myplan.service.port.MyPlanSlot;
import com.dearhyunji.guest.myplan.service.port.MyPlanSlotReader;
import com.dearhyunji.planner.proposal.domain.Proposal;
import com.dearhyunji.planner.proposal.domain.ProposalSlot;
import com.dearhyunji.planner.proposal.domain.ProposalStatus;
import com.dearhyunji.planner.proposal.repository.ProposalRepository;
import com.dearhyunji.planner.proposal.repository.ProposalSlotRepository;

/**
 * MyPlan의 MyPlanSlotReader 구현. 내 일정 후보로 쓸 제출본 칸을 쿼리 두 번(제안서·칸)으로 돌려준다.
 * 요청한 제안서 순서(null은 무시, 중복은 하나로)대로, 제안서 안에서는 Day·순서대로 담는다.
 * 가린 칸도 이름이 들어가며 열람 여부는 MyPlan이 판단한다. 공개 칸의 hint는 빈 문자열이다.
 * 열어 본 제안서는 항상 제출된 적이 있으므로, 없거나 임시저장인 제안서가 하나라도 있으면 전체를 404 NOT_FOUND로 막는다.
 * MyPlan 테스트가 이 Port만 바꿔 끼워도 다른 Proposal Port가 남도록 클래스를 따로 둔다.
 */
@Component
public class MyPlanSlotAdapter implements MyPlanSlotReader {

    private final ProposalRepository proposalRepository;
    private final ProposalSlotRepository slotRepository;

    public MyPlanSlotAdapter(ProposalRepository proposalRepository, ProposalSlotRepository slotRepository) {
        this.proposalRepository = proposalRepository;
        this.slotRepository = slotRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public List<MyPlanSlot> getSubmittedSlots(Collection<Long> proposalIds) {
        List<Long> ids = proposalIds.stream().filter(Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        long submitted = proposalRepository.findAllById(ids).stream()
                .filter(proposal -> proposal.getStatus() != ProposalStatus.DRAFT)
                .count();
        if (submitted != ids.size()) {
            throw new ApiException(CommonErrorCode.NOT_FOUND);
        }
        return slotsOf(ids);
    }

    /**
     * 이 의뢰서에 제출된 적 있는 제안서(SUBMITTED·LOCKED·EXPIRED) 전부의 칸. 제안서는 처음 제출한 순서, 안에서는 Day·순서대로.
     * 가린 칸도 그대로 넣는다(MyPlan이 열람 여부로 selectable을 정한다). 의뢰서 주인 확인은 MyPlan이 먼저 한다.
     */
    @Override
    @Transactional(readOnly = true)
    public List<MyPlanSlot> getSubmittedSlotsOfTripRequest(long tripRequestId) {
        List<Long> ids = proposalRepository.findSubmittedByTripRequest(tripRequestId).stream()
                .sorted(Comparator.comparing(Proposal::getFirstSubmittedAt,
                        Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(Proposal::getId))
                .map(Proposal::getId)
                .toList();
        return ids.isEmpty() ? List.of() : slotsOf(ids);
    }

    private List<MyPlanSlot> slotsOf(List<Long> ids) {
        Map<Long, List<ProposalSlot>> byProposal = slotRepository
                .findByProposalIdInOrderByDayNoAscSortOrderAsc(ids).stream()
                .collect(Collectors.groupingBy(ProposalSlot::getProposalId));

        List<MyPlanSlot> slots = new ArrayList<>();
        for (Long id : ids) {
            byProposal.getOrDefault(id, List.of()).forEach(slot -> slots.add(toMyPlanSlot(slot)));
        }
        return slots;
    }

    private static MyPlanSlot toMyPlanSlot(ProposalSlot slot) {
        return new MyPlanSlot(slot.getId(), slot.getProposalId(), slot.getVisitDate(), slot.getVisitTime(),
                slot.getCategory(), slot.isBlind(), slot.isBlind() ? slot.getHint() : "", slot.getName(),
                slot.getLatitude(), slot.getLongitude(), slot.getKakaoPlaceId(), slot.getNote());
    }
}
