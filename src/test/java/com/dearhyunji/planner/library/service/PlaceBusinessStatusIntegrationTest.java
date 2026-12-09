package com.dearhyunji.planner.library.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.planner.businessstatus.domain.BusinessLicenseStatus;
import com.dearhyunji.planner.businessstatus.domain.PublicBusinessLicense;
import com.dearhyunji.planner.businessstatus.domain.PublicBusinessRecord;
import com.dearhyunji.planner.businessstatus.repository.PublicBusinessLicenseRepository;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.library.domain.PlaceLibraryErrorCode;
import com.dearhyunji.planner.library.domain.PlaceLibraryItem;
import com.dearhyunji.planner.library.domain.PlaceVerificationStatus;
import com.dearhyunji.planner.library.repository.PlaceLibraryItemRepository;
import com.dearhyunji.planner.profile.service.PlannerProfileService;
import com.dearhyunji.region.dto.RegionGroupResponse;
import com.dearhyunji.region.service.RegionQueryService;

/**
 * 장소함 등록이 적재된 인허가 행으로 영업 상태를 확인하는지 본다 (ADR-0006).
 * 적재 행은 테스트끼리 공유되므로 테스트마다 다른 좌표·도로명을 쓴다.
 */
@ActiveProfiles("test")
@SpringBootTest
class PlaceBusinessStatusIntegrationTest {

    private static final AtomicInteger SPOT = new AtomicInteger();
    private static final String FOOD = "LOCALDATA_GENERAL_RESTAURANT";
    private static final String BAKERY = "LOCALDATA_BAKERY";

    @Autowired
    PlaceLibraryCommandService commandService;

    @Autowired
    PlaceLibraryItemRepository placeRepository;

    @Autowired
    PublicBusinessLicenseRepository licenseRepository;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    PlannerProfileService plannerProfileService;

    @Autowired
    RegionQueryService regionQueryService;

    double latitude;
    double longitude;
    String road;
    long plannerId;

    @BeforeEach
    void setUp() {
        // 기존 장소함 테스트(37.123, 128.123)와 겹치지 않게 테스트마다 약 1km씩 떨어진 자리를 쓴다.
        int spot = SPOT.incrementAndGet() + (int) (System.nanoTime() % 1000);
        latitude = 35.0 + spot * 0.01;
        longitude = 129.0;
        road = "검증로" + spot;
        plannerId = plannerId();
    }

    @Test
    void 영업_중인_사업장과_일치하면_공공데이터_확인으로_저장한다() {
        // 카카오에는 카페, 인허가에는 제과점으로 등록된 경우: 음식 업종 4개를 함께 찾으므로 매칭된다.
        String managementNo = license(BAKERY, "안목 빵카페", BusinessLicenseStatus.OPEN, 0);

        PlaceLibrarySnapshot registered = commandService.register(plannerId, command("안목 빵카페", PlaceCategory.CAFE));

        assertThat(registered.verificationStatus()).isEqualTo(PlaceVerificationStatus.PUBLIC_DATA_VERIFIED);
        assertThat(registered.publicDataCheckedAt()).isNotNull();
        PlaceLibraryItem saved = placeRepository.findById(registered.id()).orElseThrow();
        assertThat(saved.getPublicDataSource()).isEqualTo(BAKERY);
        assertThat(saved.getPublicDataId()).isEqualTo(managementNo);
    }

    @Test
    void 강한_일치가_모두_폐업이면_422로_거절하고_저장하지_않는다() {
        license(FOOD, "문닫은 식당", BusinessLicenseStatus.CLOSED, 0);
        long before = placeRepository.countByPlannerIdAndArchivedAtIsNull(plannerId);

        assertThatThrownBy(() -> commandService.register(plannerId, command("문닫은 식당", PlaceCategory.RESTAURANT)))
                .isInstanceOf(ApiException.class)
                .satisfies(e -> assertThat(((ApiException) e).errorCode()).isEqualTo(PlaceLibraryErrorCode.PLACE_CLOSED));
        assertThat(placeRepository.countByPlannerIdAndArchivedAtIsNull(plannerId)).isEqualTo(before);
    }

    @Test
    void 같은_자리에서_폐업_후_비슷한_이름으로_다시_열었으면_거절하지_않고_새_가게로_확인한다() {
        license(FOOD, "카페 파도", BusinessLicenseStatus.CLOSED, 0);
        String reopened = license(FOOD, "카페 파도 본점", BusinessLicenseStatus.OPEN, 1);

        PlaceLibrarySnapshot registered = commandService.register(plannerId, command("카페 파도", PlaceCategory.CAFE));

        assertThat(registered.verificationStatus()).isEqualTo(PlaceVerificationStatus.PUBLIC_DATA_VERIFIED);
        assertThat(placeRepository.findById(registered.id()).orElseThrow().getPublicDataId()).isEqualTo(reopened);
    }

    @Test
    void 대상_업종이_아니거나_일치가_없으면_카카오_정보만으로_저장하고_확인_시각을_남긴다() {
        license(FOOD, "바다 전망대", BusinessLicenseStatus.CLOSED, 0);

        PlaceLibrarySnapshot attraction = commandService.register(plannerId, command("바다 전망대", PlaceCategory.ATTRACTION));
        PlaceLibrarySnapshot unmatched = commandService.register(plannerId, command("처음 보는 식당", PlaceCategory.RESTAURANT));

        assertThat(attraction.verificationStatus()).isEqualTo(PlaceVerificationStatus.KAKAO_ONLY);
        assertThat(attraction.publicDataCheckedAt()).isNotNull();
        assertThat(unmatched.verificationStatus()).isEqualTo(PlaceVerificationStatus.KAKAO_ONLY);
        assertThat(placeRepository.findById(unmatched.id()).orElseThrow().getPublicDataId()).isNull();
    }

    /** offset: 북쪽으로 offset × 약 11m. 반환값은 관리번호. */
    private String license(String source, String name, BusinessLicenseStatus status, int offset) {
        String managementNo = "test-" + UUID.randomUUID();
        LocalDateTime now = LocalDateTime.now();
        licenseRepository.save(PublicBusinessLicense.create(source, new PublicBusinessRecord(
                managementNo, "9999999", name, "강원특별자치도 테스트시 " + road + " 1, 1층", null, status,
                status == BusinessLicenseStatus.OPEN ? "01" : "03", null,
                BigDecimal.valueOf(latitude + offset * 0.0001).setScale(8, RoundingMode.HALF_UP),
                BigDecimal.valueOf(longitude).setScale(8, RoundingMode.HALF_UP), now), now));
        return managementNo;
    }

    private PlaceRegistrationCommand command(String name, PlaceCategory category) {
        return new PlaceRegistrationCommand(
                "status-" + UUID.randomUUID().toString().substring(0, 30), name, category, "음식점 > 카페", null,
                "강원 테스트시 지번 1", "강원 테스트시 " + road + " 1",
                BigDecimal.valueOf(longitude).setScale(8, RoundingMode.HALF_UP), BigDecimal.valueOf(latitude).setScale(8, RoundingMode.HALF_UP),
                "https://place.map.kakao.com/1", "", Set.of(), false);
    }

    private long plannerId() {
        long accountId = accountLinkService.findOrCreateAccount(
                AuthProvider.GOOGLE, "business-status-" + UUID.randomUUID());
        RegionGroupResponse group = regionQueryService.getActiveRegionTree().getFirst();
        long regionId = Long.parseLong(group.travelZones().getFirst().id());
        return plannerProfileService.onboard(accountId, regionId).plannerId();
    }
}
