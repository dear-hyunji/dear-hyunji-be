package com.dearhyunji.guest.profile.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.guest.profile.domain.GuestProfile;
import com.dearhyunji.guest.profile.domain.GuestProfileErrorCode;
import com.dearhyunji.guest.profile.domain.Nickname;
import com.dearhyunji.guest.profile.domain.TermsAgreement;
import com.dearhyunji.guest.profile.domain.TermsType;
import com.dearhyunji.guest.profile.dto.SetupRequest;
import com.dearhyunji.guest.profile.repository.GuestProfileRepository;
import com.dearhyunji.guest.profile.repository.TermsAgreementRepository;
import com.dearhyunji.guest.wallet.service.WalletLedgerService;
import com.dearhyunji.region.service.RegionErrorCode;
import com.dearhyunji.region.service.port.RegionReader;
import com.dearhyunji.region.service.port.RegionSnapshot;

// 첫 정보 설정: 프로필 + 약관 동의 이력 + 지갑을 한 트랜잭션으로.
// 중간에 하나라도 실패하면 셋 다 롤백 → 프로필만 있고 지갑 없는 상태가 안 생긴다.
@Service
public class GuestSetupService {

    private final GuestProfileRepository profileRepository;
    private final TermsAgreementRepository termsRepository;
    private final RegionReader regionReader;
    private final WalletLedgerService walletLedgerService;
    private final Clock clock;

    public GuestSetupService(GuestProfileRepository profileRepository,
            TermsAgreementRepository termsRepository,
            RegionReader regionReader,
            WalletLedgerService walletLedgerService,
            Clock clock) {
        this.profileRepository = profileRepository;
        this.termsRepository = termsRepository;
        this.regionReader = regionReader;
        this.walletLedgerService = walletLedgerService;
        this.clock = clock;
    }

    @Transactional
    public long setUp(long accountId, SetupRequest request) {
        Nickname nickname = Nickname.of(request.nickname());
        long regionId = parseRegionId(request.regionId());
        // 지역 검증은 Region Owner(홍정현) Port로: 없거나 비활성·상위 그룹이면 400 REGION_INVALID.
        RegionSnapshot region = regionReader.getSelectableRegion(regionId);
        requireMandatoryTerms(request);
        boolean marketing = Boolean.TRUE.equals(request.marketing());

        // 이미 설정했으면 409. 먼저 조회로 막고,
        if (profileRepository.existsByAccountId(accountId)) {
            throw new ApiException(GuestProfileErrorCode.SETUP_ALREADY_DONE);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        GuestProfile profile;
        try {
            profile = profileRepository.saveAndFlush(
                    GuestProfile.setUp(accountId, nickname, region.id(), marketing, now));
        } catch (DataIntegrityViolationException duplicated) {
            // 동시에 두 번 들어와 조회를 둘 다 통과해도 UNIQUE에 걸린 쪽은 409.
            throw new ApiException(GuestProfileErrorCode.SETUP_ALREADY_DONE);
        }
        termsRepository.saveAll(agreements(accountId, marketing, now));
        // 지갑은 여기서 같이 연다 → 이후 충전·열람에서 '지갑 없음'을 신경 안 써도 된다.
        walletLedgerService.openWallet(profile.getId());
        return profile.getId();
    }

    // 동의 이력은 법적 증빙: 서버가 대신 true로 채우면 안 된다.
    private static void requireMandatoryTerms(SetupRequest request) {
        boolean allAgreed = Boolean.TRUE.equals(request.ageOver14())
                && Boolean.TRUE.equals(request.serviceTerms())
                && Boolean.TRUE.equals(request.privacyPolicy());
        if (!allAgreed) {
            throw new ApiException(GuestProfileErrorCode.REQUIRED_TERMS_NOT_AGREED);
        }
    }

    // 필수 약관은 위에서 확인됨, 마케팅은 동의했을 때만 이력 저장.
    private static List<TermsAgreement> agreements(long accountId, boolean marketing, LocalDateTime now) {
        List<TermsAgreement> agreements = new ArrayList<>();
        for (TermsType type : TermsType.values()) {
            if (type.required() || marketing) {
                agreements.add(TermsAgreement.agree(accountId, type, now));
            }
        }
        return agreements;
    }

    // 빈 값이면 REGION_REQUIRED, 숫자가 아니면 없는 지역이랑 같게 REGION_INVALID.
    private static long parseRegionId(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new ApiException(GuestProfileErrorCode.REGION_REQUIRED);
        }
        try {
            return Long.parseLong(raw.strip());
        } catch (NumberFormatException e) {
            throw new ApiException(RegionErrorCode.REGION_INVALID);
        }
    }
}
