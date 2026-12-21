package com.dearhyunji.guest.triprequest.service;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;
import com.dearhyunji.guest.triprequest.repository.TripRequestRepository;

@Service
public class TripRequestStatusBatch {

    public static final int REVIEW_DAYS = 14;

    private final TripRequestRepository tripRequestRepository;

    public TripRequestStatusBatch(TripRequestRepository tripRequestRepository) {
        this.tripRequestRepository = tripRequestRepository;
    }

    @Transactional
    public Result run(LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        int closed = tripRequestRepository.closeDue(TripRequestStatus.OPEN, TripRequestStatus.CLOSED, now);
        int traveled = tripRequestRepository.moveEndedBefore(
                TripRequestStatus.CLOSED, TripRequestStatus.TRAVELED, today, now);
        int ended = tripRequestRepository.moveEndedBefore(
                TripRequestStatus.TRAVELED, TripRequestStatus.ENDED, today.minusDays(REVIEW_DAYS), now);
        return new Result(closed, traveled, ended);
    }

    public record Result(int closed, int traveled, int ended) {

        public boolean changed() {
            return closed + traveled + ended > 0;
        }
    }
}
