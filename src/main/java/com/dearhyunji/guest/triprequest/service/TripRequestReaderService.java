package com.dearhyunji.guest.triprequest.service;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.guest.triprequest.domain.TripRequest;
import com.dearhyunji.guest.triprequest.domain.TripRequestRegion;
import com.dearhyunji.guest.triprequest.repository.TripRequestRepository;
import com.dearhyunji.guest.triprequest.service.port.TripClarificationView;
import com.dearhyunji.guest.triprequest.service.port.TripRequestReader;
import com.dearhyunji.guest.triprequest.service.port.TripRequestView;

@Service
public class TripRequestReaderService implements TripRequestReader {

    private final TripRequestRepository tripRequestRepository;

    public TripRequestReaderService(TripRequestRepository tripRequestRepository) {
        this.tripRequestRepository = tripRequestRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<TripRequestView> findForProposal(long tripRequestId, long regionId) {
        return tripRequestRepository.findById(tripRequestId)
                .flatMap(request -> request.getRegions().stream()
                        .filter(row -> row.getRegionId() == regionId)
                        .findFirst()
                        .map(row -> view(request, row)));
    }

    private static TripRequestView view(TripRequest request, TripRequestRegion row) {
        return new TripRequestView(
                request.getId(),
                row.getId(),
                row.getRegionId(),
                row.getStartDate(),
                row.getEndDate(),
                request.getStatus(),
                request.getAutoCloseAt(),
                request.getWomen(),
                request.getMen(),
                request.getBudgetPerPersonWon(),
                request.getPurposes(),
                request.getExcludedTransports(),
                request.getNotes(),
                request.getClarifications().stream()
                        .map(c -> new TripClarificationView(c.getQuote(), c.getQuestion(), c.getAnswer()))
                        .toList());
    }
}
