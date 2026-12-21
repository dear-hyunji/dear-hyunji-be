package com.dearhyunji.planner.proposal.service;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.guest.proposal.service.port.UnlockSummary;
import com.dearhyunji.guest.proposal.service.port.UnlockSummaryReader;
import com.dearhyunji.guest.triprequest.service.port.TripRequestProposalPort;
import com.dearhyunji.planner.proposal.domain.ProposalStatus;
import com.dearhyunji.planner.proposal.repository.ProposalReadRepository;
import com.dearhyunji.planner.proposal.repository.ProposalRepository;

/**
 * TripRequest가 쓰는 Proposal 쪽 Port 구현(states.md 1장).
 * 제출된 제안(SUBMITTED·LOCKED·EXPIRED)이 있으면 의뢰서를 고칠 수 없고,
 * 임시저장은 의뢰서 수정·삭제 트랜잭션에서 함께 지운다(권역 줄이 다시 만들어져 FK가 깨지지 않도록).
 * 내 의뢰서 목록·여행자 피드의 제안 수와 안 읽음 수는 묶음 쿼리로 센다.
 */
@Component
public class ProposalTripRequestAdapter implements TripRequestProposalPort {

    private final ProposalRepository proposalRepository;
    private final ProposalReadRepository readRepository;
    private final UnlockSummaryReader unlockSummaryReader;

    public ProposalTripRequestAdapter(ProposalRepository proposalRepository,
            ProposalReadRepository readRepository,
            UnlockSummaryReader unlockSummaryReader) {
        this.proposalRepository = proposalRepository;
        this.readRepository = readRepository;
        this.unlockSummaryReader = unlockSummaryReader;
    }

    @Override
    public long countSubmitted(long tripRequestId) {
        return proposalRepository.countByTripRequestIdAndStatusNot(tripRequestId, ProposalStatus.DRAFT);
    }

    /** 쿼리 한 번. 제출된 제안서가 없는 의뢰서는 결과에 없다(호출자가 0으로 본다). */
    @Override
    @Transactional(readOnly = true)
    public Map<Long, Long> countSubmitted(Collection<Long> tripRequestIds) {
        Set<Long> ids = ids(tripRequestIds);
        Map<Long, Long> counts = new HashMap<>();
        if (ids.isEmpty()) {
            return counts;
        }
        for (Object[] row : proposalRepository.countSubmittedByTripRequestIds(ids)) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return counts;
    }

    /**
     * 받은 제안서 목록의 unread와 같은 기준: 상세를 연 적도, 도장으로 연 적도 없는 제출된 제안서 수.
     * 쿼리 세 번(제출본 ID, 읽음, 열람 요약). 안 읽은 제안서가 없는 의뢰서는 결과에 없다.
     */
    @Override
    @Transactional(readOnly = true)
    public Map<Long, Long> countUnread(long guestProfileId, Collection<Long> tripRequestIds) {
        Set<Long> ids = ids(tripRequestIds);
        Map<Long, Long> counts = new HashMap<>();
        if (ids.isEmpty()) {
            return counts;
        }
        Map<Long, Long> requestByProposal = new HashMap<>();
        for (Object[] row : proposalRepository.findSubmittedIdsByTripRequestIds(ids)) {
            requestByProposal.put((Long) row[0], (Long) row[1]);
        }
        if (requestByProposal.isEmpty()) {
            return counts;
        }
        List<Long> proposalIds = new ArrayList<>(requestByProposal.keySet());
        Set<Long> read = new HashSet<>(readRepository.findReadProposalIds(guestProfileId, proposalIds));
        Map<Long, UnlockSummary> unlocks = unlockSummaryReader.summarizeUnlocks(guestProfileId, proposalIds);
        requestByProposal.forEach((proposalId, tripRequestId) -> {
            if (!read.contains(proposalId) && !unlocks.getOrDefault(proposalId, UnlockSummary.NONE).anyUnlocked()) {
                counts.merge(tripRequestId, 1L, Long::sum);
            }
        });
        return counts;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void discardDrafts(long tripRequestId) {
        proposalRepository.deleteByTripRequestIdAndStatus(tripRequestId, ProposalStatus.DRAFT);
    }

    private static Set<Long> ids(Collection<Long> tripRequestIds) {
        Set<Long> ids = new HashSet<>();
        tripRequestIds.stream().filter(Objects::nonNull).forEach(ids::add);
        return ids;
    }
}
