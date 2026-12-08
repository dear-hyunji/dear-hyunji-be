package com.dearhyunji.planner.proposal.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.planner.proposal.domain.Proposal;
import com.dearhyunji.planner.proposal.domain.ProposalSlot;
import com.dearhyunji.planner.proposal.domain.ProposalStatus;
import com.dearhyunji.planner.proposal.repository.ProposalRepository;
import com.dearhyunji.planner.proposal.repository.ProposalSlotRepository;
import com.dearhyunji.planner.proposal.service.port.ProposalBasePrice;
import com.dearhyunji.planner.proposal.service.port.ProposalPriceReader;
import com.dearhyunji.planner.proposal.service.port.ProposalSlotPlaceReader;
import com.dearhyunji.planner.proposal.service.port.ProposalUnlockLocker;
import com.dearhyunji.planner.proposal.service.port.ProposalUnlockTarget;
import com.dearhyunji.planner.proposal.service.port.SlotPlace;

/** 조석래 님 Unlock·MyPlan이 쓰는 Proposal Port 구현. 제출된 제안서(SUBMITTED·LOCKED)와 그 칸만 다룬다. */
@Service
public class ProposalUnlockPortService implements ProposalPriceReader, ProposalSlotPlaceReader, ProposalUnlockLocker {

    private final ProposalRepository proposalRepository;
    private final ProposalSlotRepository slotRepository;
    private final Clock clock;

    public ProposalUnlockPortService(ProposalRepository proposalRepository,
            ProposalSlotRepository slotRepository,
            Clock clock) {
        this.proposalRepository = proposalRepository;
        this.slotRepository = slotRepository;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public ProposalBasePrice getProposalBasePrice(long proposalId, Long slotId) {
        Proposal proposal = proposalRepository.findById(proposalId)
                .filter(ProposalUnlockPortService::isPublished)
                .orElseThrow(ProposalUnlockPortService::notFound);
        if (slotId == null) {
            return new ProposalBasePrice(proposalId, proposal.getFullPrice(), null, null, null);
        }
        ProposalSlot slot = slotRepository.findById(slotId)
                .filter(found -> found.getProposalId() == proposalId)
                .orElseThrow(ProposalUnlockPortService::notFound);
        return new ProposalBasePrice(proposalId, proposal.getFullPrice(), slotId, slot.getPrice(), slot.isBlind());
    }

    @Override
    @Transactional(readOnly = true)
    public List<SlotPlace> getSlotPlaces(List<Long> slotIds) {
        if (slotIds.isEmpty()) {
            return List.of();
        }
        Map<Long, ProposalSlot> slots = new HashMap<>();
        slotRepository.findAllById(new LinkedHashSet<>(slotIds)).forEach(slot -> slots.put(slot.getId(), slot));
        // 칸 행은 제출본에만 있다. 칸이 하나라도 없으면(다시 제출로 바뀐 칸 포함) 전체를 실패시킨다.
        if (slots.size() != new LinkedHashSet<>(slotIds).size()) {
            throw notFound();
        }
        Map<Long, Proposal> proposals = new HashMap<>();
        proposalRepository.findAllById(slots.values().stream().map(ProposalSlot::getProposalId).distinct().toList())
                .forEach(proposal -> proposals.put(proposal.getId(), proposal));
        return slotIds.stream().map(slotId -> {
            ProposalSlot slot = slots.get(slotId);
            Proposal proposal = proposals.get(slot.getProposalId());
            if (proposal == null || !isPublished(proposal)) {
                throw notFound();
            }
            return new SlotPlace(slot.getId(), proposal.getId(), proposal.getTripRequestId(), slot.isBlind(),
                    slot.getName(), slot.getCategory(), slot.getAddressName(), slot.getRoadAddressName(),
                    slot.getLatitude(), slot.getLongitude(), slot.getPhone(), slot.getPlaceUrl(), slot.getNote());
        }).toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public ProposalUnlockTarget lockForUnlock(long proposalId) {
        Proposal proposal = proposalRepository.findForUpdateById(proposalId).orElseThrow(ProposalUnlockPortService::notFound);
        if (proposal.getStatus() == ProposalStatus.DRAFT) {
            throw notFound();
        }
        if (proposal.getStatus() == ProposalStatus.EXPIRED) {
            throw new ApiException(CommonErrorCode.INVALID_TRANSITION);
        }
        boolean firstUnlock = proposal.lockByUnlock(LocalDateTime.now(clock));
        return new ProposalUnlockTarget(proposal.getId(), proposal.getPlannerId(), proposal.getTripRequestId(),
                proposal.getTripRequestRegionId(), proposal.getFullPrice(), firstUnlock);
    }

    private static boolean isPublished(Proposal proposal) {
        return proposal.getStatus() == ProposalStatus.SUBMITTED || proposal.getStatus() == ProposalStatus.LOCKED;
    }

    private static ApiException notFound() {
        return new ApiException(CommonErrorCode.NOT_FOUND);
    }
}
