package com.dearhyunji.guest.triprequest.service;

import java.time.Clock;
import java.time.LocalDateTime;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;

import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.guest.profile.domain.GuestProfile;
import com.dearhyunji.guest.profile.repository.GuestProfileRepository;
import com.dearhyunji.guest.triprequest.domain.TripRequest;
import com.dearhyunji.guest.triprequest.domain.TripRequestErrorCode;
import com.dearhyunji.guest.triprequest.domain.TripRequestRegion;
import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;
import com.dearhyunji.guest.triprequest.repository.TripRequestRepository;
import com.dearhyunji.guest.triprequest.service.port.ProposalEligibility;
import com.dearhyunji.guest.triprequest.service.port.ProposalEligibility.Reason;
import com.dearhyunji.guest.triprequest.service.port.ProposalTarget;
import com.dearhyunji.guest.triprequest.service.port.TripRequestProposalGate;
import com.dearhyunji.planner.profile.service.port.PlannerProfileReader;

@Service
public class TripRequestProposalGateService implements TripRequestProposalGate {

    private final TripRequestRepository tripRequestRepository;
    private final GuestProfileRepository guestProfileRepository;
    private final PlannerProfileReader plannerProfileReader;
    private final EntityManager entityManager;
    private final TransactionTemplate freshRead;
    private final Clock clock;

    public TripRequestProposalGateService(TripRequestRepository tripRequestRepository,
            GuestProfileRepository guestProfileRepository,
            PlannerProfileReader plannerProfileReader,
            EntityManager entityManager,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this.tripRequestRepository = tripRequestRepository;
        this.guestProfileRepository = guestProfileRepository;
        this.plannerProfileReader = plannerProfileReader;
        this.entityManager = entityManager;
        this.freshRead = new TransactionTemplate(transactionManager);
        this.freshRead.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.freshRead.setReadOnly(true);
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public ProposalEligibility canPropose(long tripRequestRegionId, long plannerId) {
        TripRequest request = tripRequestRepository.findIdByRegionRowId(tripRequestRegionId)
                .flatMap(tripRequestRepository::findById)
                .orElse(null);
        if (request == null) {
            return ProposalEligibility.denied(Reason.REQUEST_NOT_FOUND, null);
        }
        if (!acceptsProposal(request)) {
            return ProposalEligibility.denied(Reason.REQUEST_CLOSED, request.getStatus());
        }
        if (isOwnRequest(request, plannerId)) {
            return ProposalEligibility.denied(Reason.OWN_REQUEST, request.getStatus());
        }
        return ProposalEligibility.allowed(request.getStatus());
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public ProposalTarget checkAndLockForProposalSubmission(long tripRequestRegionId, long plannerId) {
        long tripRequestId = freshRead
                .execute(status -> tripRequestRepository.findIdByRegionRowId(tripRequestRegionId))
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        TripRequest request = entityManager.getReference(TripRequest.class, tripRequestId);
        try {
            entityManager.refresh(request, LockModeType.PESSIMISTIC_WRITE);
        } catch (EntityNotFoundException deleted) {
            throw new ApiException(CommonErrorCode.NOT_FOUND);
        }
        if (!acceptsProposal(request)) {
            throw new ApiException(TripRequestErrorCode.REQUEST_CLOSED);
        }
        if (isOwnRequest(request, plannerId)) {
            throw new ApiException(TripRequestErrorCode.SELF_PROPOSAL);
        }
        TripRequestRegion row = tripRequestRepository.findRegionRowForUpdate(tripRequestId, tripRequestRegionId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        return new ProposalTarget(request.getId(), row.getId(), row.getRegionId(), row.getStartDate(),
                row.getEndDate());
    }

    private boolean acceptsProposal(TripRequest request) {
        return request.getStatus() == TripRequestStatus.OPEN
                && LocalDateTime.now(clock).isBefore(request.getAutoCloseAt());
    }

    private boolean isOwnRequest(TripRequest request, long plannerId) {
        long plannerAccountId = plannerProfileReader.getByPlannerId(plannerId).accountId();
        return guestProfileRepository.findById(request.getGuestProfileId())
                .map(GuestProfile::getAccountId)
                .map(ownerAccountId -> ownerAccountId == plannerAccountId)
                .orElse(false);
    }
}
