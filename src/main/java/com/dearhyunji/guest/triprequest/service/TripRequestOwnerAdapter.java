package com.dearhyunji.guest.triprequest.service;

import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.guest.triprequest.domain.TripRequest;
import com.dearhyunji.guest.triprequest.repository.TripRequestRepository;
import com.dearhyunji.guest.triprequest.service.port.TripRequestOwnerReader;

/** 받은 제안서 목록(Proposal)이 의뢰서 주인인지 확인할 때 쓴다. */
@Component
public class TripRequestOwnerAdapter implements TripRequestOwnerReader {

    private final TripRequestRepository tripRequestRepository;

    public TripRequestOwnerAdapter(TripRequestRepository tripRequestRepository) {
        this.tripRequestRepository = tripRequestRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Long> findOwnerGuestProfileId(long tripRequestId) {
        return tripRequestRepository.findById(tripRequestId).map(TripRequest::getGuestProfileId);
    }
}
