package com.dearhyunji.guest.myplan.service;

import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.dearhyunji.guest.myplan.service.port.MyPlanSlot;
import com.dearhyunji.guest.myplan.service.port.MyPlanSlotReader;
import com.dearhyunji.guest.proposal.domain.Unlock;
import com.dearhyunji.guest.proposal.domain.UnlockScope;
import com.dearhyunji.guest.proposal.repository.UnlockRepository;
import com.dearhyunji.guest.proposal.service.port.ProposalCard;
import com.dearhyunji.guest.proposal.service.port.ProposalCardReader;
import com.dearhyunji.guest.triprequest.domain.TripRequest;
import com.dearhyunji.region.service.port.RegionReader;

@Component
class MyPlanCandidateLoader {

    private final UnlockRepository unlockRepository;
    private final MyPlanSlotReader slotReader;
    private final ProposalCardReader proposalCardReader;
    private final RegionReader regionReader;

    MyPlanCandidateLoader(UnlockRepository unlockRepository, MyPlanSlotReader slotReader,
            ProposalCardReader proposalCardReader, RegionReader regionReader) {
        this.unlockRepository = unlockRepository;
        this.slotReader = slotReader;
        this.proposalCardReader = proposalCardReader;
        this.regionReader = regionReader;
    }

    MyPlanCandidates load(long guestProfileId, TripRequest request) {
        List<Unlock> unlocks = unlockRepository.findByGuestProfileIdAndTripRequestIdOrderById(guestProfileId,
                request.getId());
        if (unlocks.isEmpty()) {
            return new MyPlanCandidates(List.of());
        }
        Set<Long> proposalIds = new LinkedHashSet<>();
        Set<Long> allUnlocked = new HashSet<>();
        Set<Long> unlockedSlots = new HashSet<>();
        for (Unlock unlock : unlocks) {
            proposalIds.add(unlock.getProposalId());
            if (unlock.getScope() == UnlockScope.ALL) {
                allUnlocked.add(unlock.getProposalId());
            } else {
                unlockedSlots.add(unlock.getProposalSlotId());
            }
        }
        Map<Long, String> labels = plannerLabels(proposalCardReader.getProposalCards(proposalIds));
        long lastDay = days(request);
        List<MyPlanCandidates.Candidate> candidates = new ArrayList<>();
        for (MyPlanSlot slot : slotReader.getSubmittedSlots(proposalIds)) {
            long day = ChronoUnit.DAYS.between(request.getStartDate(), slot.visitDate()) + 1;
            if (day < 1 || day > lastDay) {
                continue;
            }
            boolean selectable = !slot.blind() || allUnlocked.contains(slot.proposalId())
                    || unlockedSlots.contains(slot.slotId());
            candidates.add(new MyPlanCandidates.Candidate(slot, (int) day, labels.get(slot.proposalId()),
                    selectable));
        }
        candidates.sort(Comparator.comparingInt(MyPlanCandidates.Candidate::day)
                .thenComparing(candidate -> candidate.slot().time()));
        return new MyPlanCandidates(candidates);
    }

    static long days(TripRequest request) {
        return ChronoUnit.DAYS.between(request.getStartDate(), request.getEndDate()) + 1;
    }

    private Map<Long, String> plannerLabels(Map<Long, ProposalCard> cards) {
        Map<Long, String> regionNames = new HashMap<>();
        Map<Long, String> labels = new HashMap<>();
        cards.forEach((proposalId, card) -> labels.put(proposalId,
                regionNames.computeIfAbsent(card.regionId(), id -> regionReader.getRegion(id).name()) + " 현지"));
        return labels;
    }
}
