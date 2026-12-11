package com.dearhyunji.guest.triprequest.service.port;

import java.util.Optional;

public interface TripRequestOwnerReader {

    /** 의뢰서를 쓴 여행자 프로필 ID. 의뢰서가 없으면 빈 값. */
    Optional<Long> findOwnerGuestProfileId(long tripRequestId);
}
