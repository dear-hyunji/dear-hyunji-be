package com.dearhyunji.guest.triprequest.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.common.security.SecurityErrorCode;
import com.dearhyunji.guest.profile.domain.GuestProfile;
import com.dearhyunji.guest.profile.domain.GuestProfileErrorCode;
import com.dearhyunji.guest.profile.repository.GuestProfileRepository;
import com.dearhyunji.guest.triprequest.domain.Transport;
import com.dearhyunji.guest.triprequest.domain.TripClarification;
import com.dearhyunji.guest.triprequest.domain.TripLeg;
import com.dearhyunji.guest.triprequest.domain.TripPurpose;
import com.dearhyunji.guest.triprequest.domain.TripRequest;
import com.dearhyunji.guest.triprequest.domain.TripRequestErrorCode;
import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;
import com.dearhyunji.guest.triprequest.dto.ClarifyAnswerInput;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.repository.TripRequestRepository;
import com.dearhyunji.guest.triprequest.service.port.HeldDraft;
import com.dearhyunji.guest.triprequest.service.port.TripRequestProposalPort;
import com.dearhyunji.region.service.RegionErrorCode;
import com.dearhyunji.region.service.port.RegionReader;

// 의뢰서 쓰기. 여기서는 JSON 값을 도메인 값으로 바꾸는 일만 하고, 규칙 판단은 TripRequest.open()이 한다.
@Service
public class TripRequestCommandService {

    private final TripRequestRepository tripRequestRepository;
    private final GuestProfileRepository guestProfileRepository;
    private final RegionReader regionReader;
    private final TripRequestProposalPort proposalPort;
    private final Clock clock;

    public TripRequestCommandService(TripRequestRepository tripRequestRepository,
            GuestProfileRepository guestProfileRepository,
            RegionReader regionReader,
            TripRequestProposalPort proposalPort,
            Clock clock) {
        this.tripRequestRepository = tripRequestRepository;
        this.guestProfileRepository = guestProfileRepository;
        this.regionReader = regionReader;
        this.proposalPort = proposalPort;
        this.clock = clock;
    }

    @Transactional
    public long create(long accountId, TripRequestInput input) {
        // 주인은 요청 본문이 아니라 세션 계정으로 정한다 → 남의 프로필로 의뢰서를 못 만든다.
        GuestProfile profile = guestProfileRepository.findByAccountId(accountId)
                .orElseThrow(() -> new ApiException(GuestProfileErrorCode.SETUP_REQUIRED));

        TripRequest request = draft(profile.getId(), input);
        if (input.sourceTripRequestId() != null && !input.sourceTripRequestId().isBlank()) {
            request.linkSource(ownedRequest(profile.getId(), parseId(input.sourceTripRequestId())));
        }
        return tripRequestRepository.save(request).getId();
    }

    @Transactional
    public void revise(long accountId, long tripRequestId, TripRequestInput input) {
        TripRequest request = lockEditable(accountId, tripRequestId);
        TripRequest draft = draft(request.getGuestProfileId(), input);
        boolean legsChanged = !request.hasSameLegsAs(draft);
        // 권역·날짜가 바뀌면 권역 줄을 다시 만든다. 플래너 임시저장은 그동안 들고 있다가, 같은 권역이 남으면 새 날짜로 옮겨 다시 만든다.
        List<HeldDraft> drafts = List.of();
        if (legsChanged) {
            drafts = proposalPort.holdDrafts(tripRequestId);
            request.clearLegs();
        }
        request.clearContents();
        tripRequestRepository.flush();
        LocalDateTime now = LocalDateTime.now(clock);
        request.reviseFrom(draft, now);
        if (legsChanged) {
            request.copyLegsFrom(draft, now);
            tripRequestRepository.flush();
            proposalPort.restoreDrafts(tripRequestId, drafts);
        }
    }

    @Transactional
    public void delete(long accountId, long tripRequestId) {
        TripRequest request = lockEditable(accountId, tripRequestId);
        proposalPort.discardDrafts(tripRequestId);
        tripRequestRepository.detachCopiesOf(tripRequestId);
        tripRequestRepository.delete(request);
    }

    private TripRequest lockEditable(long accountId, long tripRequestId) {
        TripRequest request = tripRequestRepository.findByIdForUpdate(tripRequestId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        Long profileId = guestProfileRepository.findByAccountId(accountId).map(GuestProfile::getId).orElse(null);
        if (!request.isOwnedBy(profileId)) {
            throw new ApiException(SecurityErrorCode.FORBIDDEN);
        }
        if (!request.isEditableAt(LocalDateTime.now(clock))) {
            throw new ApiException(TripRequestErrorCode.REQUEST_CLOSED);
        }
        if (proposalPort.countSubmitted(tripRequestId) > 0) {
            throw new ApiException(TripRequestErrorCode.REQUEST_LOCKED);
        }
        return request;
    }

    private TripRequest ownedRequest(long guestProfileId, long tripRequestId) {
        TripRequest request = tripRequestRepository.findById(tripRequestId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        if (!request.isOwnedBy(guestProfileId)) {
            throw new ApiException(SecurityErrorCode.FORBIDDEN);
        }
        return request;
    }

    private TripRequest draft(long guestProfileId, TripRequestInput input) {
        return TripRequest.open(
                guestProfileId,
                legs(input.regions()),
                input.women(),
                input.men(),
                input.budgetPerPersonWon(),
                purposes(input.purposes()),
                excludedTransports(input.excludedTransports()),
                input.notes(),
                clarifications(input.clarifications()),
                LocalDateTime.now(clock));
    }

    private static List<TripClarification> clarifications(List<ClarifyAnswerInput> answers) {
        if (answers == null) {
            return List.of();
        }
        return answers.stream()
                .map(answer -> answer == null ? null
                        : new TripClarification(answer.quote(), answer.question(), answer.answer()))
                .toList();
    }

    private static long parseId(String raw) {
        try {
            return Long.parseLong(raw.strip());
        } catch (NumberFormatException e) {
            throw new ApiException(CommonErrorCode.NOT_FOUND);
        }
    }

    @Transactional
    public void close(long accountId, long tripRequestId) {
        TripRequest request = tripRequestRepository.findById(tripRequestId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        Long profileId = guestProfileRepository.findByAccountId(accountId).map(GuestProfile::getId).orElse(null);
        if (!request.isOwnedBy(profileId)) {
            throw new ApiException(SecurityErrorCode.FORBIDDEN);
        }
        int closed = tripRequestRepository.close(tripRequestId, TripRequestStatus.OPEN, TripRequestStatus.CLOSED,
                LocalDateTime.now(clock));
        if (closed == 0) {
            throw new ApiException(CommonErrorCode.INVALID_TRANSITION);
        }
    }

    private List<TripLeg> legs(List<TripRegionInput> regions) {
        if (regions == null || regions.isEmpty()) {
            throw new ApiException(TripRequestErrorCode.REGION_REQUIRED);
        }
        // 개수부터 본다: 4개 이상이면 지역 조회를 돌릴 필요도 없다.
        if (regions.size() > TripRequest.MAX_REGIONS) {
            throw new ApiException(TripRequestErrorCode.TOO_MANY_REGIONS);
        }
        return regions.stream().map(this::leg).toList();
    }

    // regions: [null]처럼 빈 칸이 오면 권역을 안 고른 것과 같게 400 (NPE로 500이 나지 않게).
    private TripLeg leg(TripRegionInput region) {
        if (region == null) {
            throw new ApiException(TripRequestErrorCode.REGION_REQUIRED);
        }
        return new TripLeg(selectableRegionId(region.regionId()), region.startDate(), region.endDate());
    }

    // 여행권역 검증은 Region Owner(홍정현) Port로. 상위 그룹·비활성 권역이면 400 REGION_INVALID.
    private long selectableRegionId(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ApiException(TripRequestErrorCode.REGION_REQUIRED);
        }
        long regionId;
        try {
            regionId = Long.parseLong(raw.strip());
        } catch (NumberFormatException e) {
            throw new ApiException(RegionErrorCode.REGION_INVALID);
        }
        return regionReader.getSelectableRegion(regionId).id();
    }

    private static List<TripPurpose> purposes(List<String> labels) {
        if (labels == null) {
            return List.of();
        }
        return labels.stream().map(TripPurpose::fromLabel).toList();
    }

    private static Set<Transport> excludedTransports(List<String> labels) {
        if (labels == null) {
            return Set.of();
        }
        Set<Transport> transports = new LinkedHashSet<>();
        labels.forEach(label -> transports.add(Transport.fromLabel(label)));
        return transports;
    }
}
