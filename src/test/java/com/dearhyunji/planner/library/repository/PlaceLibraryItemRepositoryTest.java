package com.dearhyunji.planner.library.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.library.domain.PlaceLibraryItem;
import com.dearhyunji.planner.profile.service.PlannerProfileService;
import com.dearhyunji.region.dto.RegionGroupResponse;
import com.dearhyunji.region.service.RegionQueryService;

@ActiveProfiles("test")
@SpringBootTest
@Transactional
class PlaceLibraryItemRepositoryTest {

    @Autowired
    PlaceLibraryItemRepository repository;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    PlannerProfileService plannerProfileService;

    @Autowired
    RegionQueryService regionQueryService;

    @Test
    void savesClosedDaysAndQueriesOnlyActiveOwnedPlaces() {
        long plannerId = plannerId();
        PlaceLibraryItem saved = repository.saveAndFlush(place(plannerId, "kakao-1"));

        assertThat(repository.countByPlannerIdAndArchivedAtIsNull(plannerId)).isOne();
        assertThat(repository.findByIdAndPlannerIdAndArchivedAtIsNull(saved.getId(), plannerId))
                .get()
                .satisfies(found -> assertThat(found.getClosedDays())
                        .containsExactlyInAnyOrder(ClosedDay.MONDAY, ClosedDay.TUESDAY));

        saved.archive(LocalDateTime.of(2026, 12, 7, 13, 0));
        repository.flush();

        assertThat(repository.countByPlannerIdAndArchivedAtIsNull(plannerId)).isZero();
        assertThat(repository.findByIdAndPlannerIdAndArchivedAtIsNull(saved.getId(), plannerId)).isEmpty();
        assertThat(repository.findByPlannerIdAndKakaoPlaceId(plannerId, "kakao-1")).isPresent();
    }

    @Test
    void sameKakaoPlaceCanBelongToDifferentPlanners() {
        long firstPlannerId = plannerId();
        long secondPlannerId = plannerId();

        repository.save(place(firstPlannerId, "same-kakao"));
        repository.saveAndFlush(place(secondPlannerId, "same-kakao"));

        assertThat(repository.countByPlannerIdAndArchivedAtIsNull(firstPlannerId)).isOne();
        assertThat(repository.countByPlannerIdAndArchivedAtIsNull(secondPlannerId)).isOne();
    }

    private long plannerId() {
        long accountId = accountLinkService.findOrCreateAccount(
                AuthProvider.GOOGLE, "library-" + UUID.randomUUID());
        RegionGroupResponse group = regionQueryService.getActiveRegionTree().getFirst();
        long regionId = Long.parseLong(group.travelZones().getFirst().id());
        return plannerProfileService.onboard(accountId, regionId).plannerId();
    }

    private static PlaceLibraryItem place(long plannerId, String kakaoPlaceId) {
        return PlaceLibraryItem.register(
                plannerId,
                kakaoPlaceId,
                "안목 카페",
                PlaceCategory.CAFE,
                "음식점 > 카페",
                "033-123-4567",
                "강원특별자치도 강릉시 창해로 1",
                null,
                new BigDecimal("128.12345678"),
                new BigDecimal("37.12345678"),
                "https://place.map.kakao.com/123",
                "바다가 보이는 카페",
                Set.of(ClosedDay.MONDAY, ClosedDay.TUESDAY),
                true,
                LocalDateTime.of(2026, 12, 7, 12, 0));
    }
}
