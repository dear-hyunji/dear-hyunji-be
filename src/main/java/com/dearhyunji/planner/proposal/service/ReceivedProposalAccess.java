package com.dearhyunji.planner.proposal.service;

import org.springframework.stereotype.Component;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.common.security.SecurityErrorCode;
import com.dearhyunji.guest.profile.domain.GuestProfileErrorCode;
import com.dearhyunji.guest.profile.service.port.GuestProfileReader;
import com.dearhyunji.guest.profile.service.port.GuestProfileSnapshot;
import com.dearhyunji.guest.triprequest.service.port.TripRequestOwnerReader;
import com.dearhyunji.region.service.port.RegionReader;

/** 받은 제안서 목록·상세가 함께 쓰는 여행자 확인과 현지 표시 이름. */
@Component
class ReceivedProposalAccess {

    private final GuestProfileReader guestProfileReader;
    private final TripRequestOwnerReader ownerReader;
    private final RegionReader regionReader;

    ReceivedProposalAccess(GuestProfileReader guestProfileReader, TripRequestOwnerReader ownerReader,
            RegionReader regionReader) {
        this.guestProfileReader = guestProfileReader;
        this.ownerReader = ownerReader;
        this.regionReader = regionReader;
    }

    /** 여행자 최초 설정 전이면 409 SETUP_REQUIRED. */
    long guestProfileId(long accountId) {
        return guestProfileReader.findByAccountId(accountId)
                .map(GuestProfileSnapshot::guestProfileId)
                .orElseThrow(() -> new ApiException(GuestProfileErrorCode.SETUP_REQUIRED));
    }

    /** 의뢰서가 없으면 404 NOT_FOUND, 주인이 아니면 403 FORBIDDEN. */
    void requireOwner(long guestProfileId, long tripRequestId) {
        long ownerId = ownerReader.findOwnerGuestProfileId(tripRequestId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        if (ownerId != guestProfileId) {
            throw new ApiException(SecurityErrorCode.FORBIDDEN);
        }
    }

    /** 제안서 권역 이름 + " 현지". 예: 강릉 현지 */
    String plannerLabel(long regionId) {
        return regionReader.getRegion(regionId).name() + " 현지";
    }
}
