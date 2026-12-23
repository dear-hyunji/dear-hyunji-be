package com.dearhyunji.planner.library.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.ClosedDaysSource;
import com.dearhyunji.planner.library.domain.LibraryPlaceStatus;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.library.domain.PlaceLibraryErrorCode;
import com.dearhyunji.planner.library.domain.PlaceLibraryItem;
import com.dearhyunji.planner.library.repository.PlaceLibraryItemRepository;
import com.dearhyunji.planner.library.service.port.OwnedPlaceSnapshot;
import com.dearhyunji.planner.profile.service.PlannerProfileService;
import com.dearhyunji.region.dto.RegionGroupResponse;
import com.dearhyunji.region.service.RegionQueryService;

@ActiveProfiles("test")
@SpringBootTest
class PlaceLibraryServiceIntegrationTest {

    @Autowired
    PlaceLibraryCommandService commandService;

    @Autowired
    PlaceLibraryQueryService queryService;

    @Autowired
    PlaceLibraryItemRepository repository;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    PlannerProfileService plannerProfileService;

    @Autowired
    RegionQueryService regionQueryService;

    @Test
    void registersUpdatesFiltersAndArchivesOwnedPlace() {
        long plannerId = plannerId();
        PlaceLibrarySnapshot registered = commandService.register(
                plannerId, command("service-place", PlaceCategory.CAFE, Set.of(), false));

        assertThat(registered.closedDaysSource()).isEqualTo(ClosedDaysSource.UNCONFIRMED);
        assertThat(queryService.activeCount(plannerId)).isOne();
        assertThat(queryService.activePlaces(plannerId, PlaceCategory.CAFE, LibraryPlaceStatus.OPEN))
                .extracting(PlaceLibrarySnapshot::id)
                .containsExactly(registered.id());
        assertThat(queryService.activePlaces(plannerId, PlaceCategory.RESTAURANT, null)).isEmpty();

        PlaceLibrarySnapshot updated = commandService.update(
                plannerId,
                registered.id(),
                registered.version(),
                new PlaceUpdateCommand("월요일 확인", Set.of(ClosedDay.MONDAY), true));

        assertThat(updated.closedDays()).containsExactly(ClosedDay.MONDAY);
        assertThat(updated.closedDaysSource()).isEqualTo(ClosedDaysSource.PLANNER_CONFIRMED);
        assertThat(updated.closedDaysCheckedAt()).isNotNull();

        commandService.archive(plannerId, registered.id(), updated.version());

        assertThat(queryService.activeCount(plannerId)).isZero();
        assertThat(queryService.activePlaces(plannerId, null, null)).isEmpty();
    }

    @Test
    void rejectsDuplicateActivePlaceAndOtherPlannerAccess() {
        long ownerId = plannerId();
        long otherPlannerId = plannerId();
        PlaceRegistrationCommand command = command("duplicate-place", PlaceCategory.CAFE, Set.of(), false);
        PlaceLibrarySnapshot registered = commandService.register(ownerId, command);

        expectError(() -> commandService.register(ownerId, command), PlaceLibraryErrorCode.DUPLICATE_PLACE);
        expectError(
                () -> commandService.update(
                        otherPlannerId,
                        registered.id(),
                        registered.version(),
                        new PlaceUpdateCommand("타인 수정", Set.of(), false)),
                PlaceLibraryErrorCode.LIBRARY_PLACE_NOT_FOUND);
        expectError(
                () -> commandService.archive(otherPlannerId, registered.id(), registered.version()),
                PlaceLibraryErrorCode.LIBRARY_PLACE_NOT_FOUND);
    }

    @Test
    void staleVersionCannotOverwriteOrArchiveNewerChange() {
        long plannerId = plannerId();
        PlaceLibrarySnapshot registered = commandService.register(
                plannerId, command("stale-version", PlaceCategory.CAFE, Set.of(), false));
        PlaceLibrarySnapshot firstTab = commandService.update(
                plannerId, registered.id(), registered.version(),
                new PlaceUpdateCommand("첫 번째 탭", Set.of(), false));
        assertThat(firstTab.version()).isGreaterThan(registered.version());

        expectError(
                () -> commandService.update(
                        plannerId, registered.id(), registered.version(),
                        new PlaceUpdateCommand("두 번째 탭", Set.of(), false)),
                PlaceLibraryErrorCode.PLACE_UPDATE_CONFLICT);
        expectError(
                () -> commandService.archive(plannerId, registered.id(), registered.version()),
                PlaceLibraryErrorCode.PLACE_UPDATE_CONFLICT);

        assertThat(queryService.activePlaces(plannerId, null, null))
                .singleElement()
                .satisfies(place -> assertThat(place.memo()).isEqualTo("첫 번째 탭"));
        commandService.archive(plannerId, registered.id(), firstTab.version());
        assertThat(queryService.activeCount(plannerId)).isZero();
    }

    @Test
    void onlyPlaceUniqueViolationIsTreatedAsDuplicatePlace() {
        long plannerId = plannerId();
        LocalDateTime now = LocalDateTime.of(2026, 12, 7, 12, 0);
        repository.saveAndFlush(entity(plannerId, "unique-violation", now));

        assertThatThrownBy(() -> repository.saveAndFlush(entity(plannerId, "unique-violation", now)))
                .isInstanceOfSatisfying(DataIntegrityViolationException.class,
                        violation -> assertThat(PlaceLibraryCommandService.isDuplicatePlace(violation)).isTrue());
        assertThatThrownBy(() -> repository.saveAndFlush(entity(Long.MAX_VALUE, "missing-planner", now)))
                .isInstanceOfSatisfying(DataIntegrityViolationException.class,
                        violation -> assertThat(PlaceLibraryCommandService.isDuplicatePlace(violation)).isFalse());
    }

    @Test
    void restoresArchivedPlaceWithLatestKakaoSnapshot() {
        long plannerId = plannerId();
        PlaceRegistrationCommand original = command("restore-place", PlaceCategory.CAFE, Set.of(), false);
        PlaceLibrarySnapshot registered = commandService.register(plannerId, original);
        commandService.archive(plannerId, registered.id(), registered.version());

        PlaceRegistrationCommand refreshed = new PlaceRegistrationCommand(
                original.kakaoPlaceId(),
                "이름이 바뀐 카페",
                PlaceCategory.CAFE,
                original.kakaoCategoryName(),
                original.phone(),
                original.addressName(),
                original.roadAddressName(),
                original.longitude(),
                original.latitude(),
                original.placeUrl(),
                "복원 메모",
                Set.of(ClosedDay.TUESDAY),
                true);
        PlaceLibrarySnapshot restored = commandService.register(plannerId, refreshed);

        assertThat(restored.id()).isEqualTo(registered.id());
        assertThat(restored.name()).isEqualTo("이름이 바뀐 카페");
        assertThat(restored.memo()).isEqualTo("복원 메모");
        assertThat(restored.closedDays()).containsExactly(ClosedDay.TUESDAY);
        assertThat(restored.archivedAt()).isNull();
        assertThat(queryService.activeCount(plannerId)).isOne();
        // 작성 화면 지도용으로 목록 응답에 카카오 좌표가 그대로 내려간다.
        com.dearhyunji.planner.library.dto.LibraryPlaceResponse response =
                com.dearhyunji.planner.library.dto.LibraryPlaceResponse.from(restored);
        assertThat(response.latitude()).isEqualByComparingTo(original.latitude());
        assertThat(response.longitude()).isEqualByComparingTo(original.longitude());
    }

    @Test
    void archivedRestoreAlsoRespectsThreeHundredPlaceLimit() {
        long plannerId = plannerId();
        PlaceRegistrationCommand archivedCommand = command(
                "archived-at-capacity", PlaceCategory.CAFE, Set.of(), false);
        PlaceLibrarySnapshot archived = commandService.register(plannerId, archivedCommand);
        commandService.archive(plannerId, archived.id(), archived.version());

        List<PlaceLibraryItem> activeItems = new ArrayList<>();
        LocalDateTime now = LocalDateTime.of(2026, 12, 7, 12, 0);
        for (int index = 0; index < PlaceLibraryCommandService.MAX_ACTIVE_PLACES; index++) {
            activeItems.add(entity(plannerId, "capacity-" + index, now));
        }
        repository.saveAllAndFlush(activeItems);

        expectError(
                () -> commandService.register(plannerId, archivedCommand),
                PlaceLibraryErrorCode.LIBRARY_FULL);
        assertThat(queryService.activeCount(plannerId))
                .isEqualTo(PlaceLibraryCommandService.MAX_ACTIVE_PLACES);
        assertThat(repository.findByPlannerIdAndKakaoPlaceId(plannerId, archivedCommand.kakaoPlaceId()))
                .get()
                .extracting(PlaceLibraryItem::isArchived)
                .isEqualTo(true);
    }

    @Test
    void concurrentRegistrationsCannotExceedThreeHundredActivePlaces() throws Exception {
        long plannerId = plannerId();
        LocalDateTime now = LocalDateTime.of(2026, 12, 7, 12, 0);
        List<PlaceLibraryItem> activeItems = new ArrayList<>();
        for (int index = 0; index < PlaceLibraryCommandService.MAX_ACTIVE_PLACES - 1; index++) {
            activeItems.add(entity(plannerId, "race-capacity-" + index, now));
        }
        repository.saveAllAndFlush(activeItems);

        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger full = new AtomicInteger();
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<?>> futures = List.of(
                    executor.submit(() -> registerAtCapacity(plannerId, "race-first", start, succeeded, full)),
                    executor.submit(() -> registerAtCapacity(plannerId, "race-second", start, succeeded, full)));
            start.countDown();
            for (Future<?> future : futures) {
                future.get();
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(succeeded).hasValue(1);
        assertThat(full).hasValue(1);
        assertThat(queryService.activeCount(plannerId))
                .isEqualTo(PlaceLibraryCommandService.MAX_ACTIVE_PLACES);
    }

    @Test
    void validatesMemoAndClosedDaysBeforeWriting() {
        long plannerId = plannerId();

        expectError(
                () -> commandService.register(
                        plannerId,
                        command("invalid-days", PlaceCategory.CAFE, Set.of(ClosedDay.MONDAY), false)),
                PlaceLibraryErrorCode.INVALID_CLOSED_DAYS);
        expectError(
                () -> commandService.register(
                        plannerId,
                        new PlaceRegistrationCommand(
                                "long-memo", "카페", PlaceCategory.CAFE, "음식점 > 카페", null,
                                "강원특별자치도 강릉시 창해로 1", null,
                                new BigDecimal("128.12345678"), new BigDecimal("37.12345678"),
                                "https://place.map.kakao.com/123", "m".repeat(1001), Set.of(), false)),
                PlaceLibraryErrorCode.MEMO_TOO_LONG);

        assertThat(queryService.activeCount(plannerId)).isZero();
    }

    @Test
    void ownedActivePlacesKeepRequestOrderAndFailWholeRequestForUnusablePlace() {
        long plannerId = plannerId();
        long otherPlannerId = plannerId();
        PlaceLibrarySnapshot first = commandService.register(
                plannerId, command("owned-first", PlaceCategory.CAFE, Set.of(ClosedDay.SUNDAY, ClosedDay.MONDAY), true));
        PlaceLibrarySnapshot second = commandService.register(
                plannerId, command("owned-second", PlaceCategory.RESTAURANT, Set.of(), false));
        PlaceLibrarySnapshot archived = commandService.register(
                plannerId, command("owned-archived", PlaceCategory.CAFE, Set.of(), false));
        commandService.archive(plannerId, archived.id(), archived.version());
        PlaceLibrarySnapshot others = commandService.register(
                otherPlannerId, command("owned-other", PlaceCategory.CAFE, Set.of(), false));

        List<OwnedPlaceSnapshot> places = queryService.getOwnedActivePlaces(
                plannerId, List.of(second.id(), first.id(), second.id()));

        assertThat(places).extracting(OwnedPlaceSnapshot::libraryPlaceId)
                .containsExactly(second.id(), first.id(), second.id());
        assertThat(places.get(1).kakaoPlaceId()).isEqualTo("owned-first");
        assertThat(places.get(1).closedDays()).containsExactly(ClosedDay.MONDAY, ClosedDay.SUNDAY);
        assertThat(places.get(1).closedDaysSource()).isEqualTo(ClosedDaysSource.PLANNER_CONFIRMED);
        assertThat(queryService.getOwnedActivePlaces(plannerId, List.of())).isEmpty();

        expectError(() -> queryService.getOwnedActivePlaces(plannerId, List.of(first.id(), archived.id())),
                PlaceLibraryErrorCode.LIBRARY_PLACE_NOT_FOUND);
        expectError(() -> queryService.getOwnedActivePlaces(plannerId, List.of(first.id(), others.id())),
                PlaceLibraryErrorCode.LIBRARY_PLACE_NOT_FOUND);
        expectError(() -> queryService.getOwnedActivePlaces(plannerId, List.of(first.id(), Long.MAX_VALUE)),
                PlaceLibraryErrorCode.LIBRARY_PLACE_NOT_FOUND);
    }

    private long plannerId() {
        long accountId = accountLinkService.findOrCreateAccount(
                AuthProvider.GOOGLE, "library-service-" + UUID.randomUUID());
        RegionGroupResponse group = regionQueryService.getActiveRegionTree().getFirst();
        long regionId = Long.parseLong(group.travelZones().getFirst().id());
        return plannerProfileService.onboard(accountId, regionId).plannerId();
    }

    private static PlaceRegistrationCommand command(
            String kakaoPlaceId, PlaceCategory category, Set<ClosedDay> closedDays, boolean confirmed) {
        return new PlaceRegistrationCommand(
                kakaoPlaceId,
                "안목 카페",
                category,
                "음식점 > 카페",
                "033-123-4567",
                "강원특별자치도 강릉시 창해로 1",
                null,
                new BigDecimal("128.12345678"),
                new BigDecimal("37.12345678"),
                "https://place.map.kakao.com/123",
                "바다가 보이는 카페",
                closedDays,
                confirmed);
    }

    private static PlaceLibraryItem entity(long plannerId, String kakaoPlaceId, LocalDateTime now) {
        return PlaceLibraryItem.register(
                plannerId,
                kakaoPlaceId,
                "장소 " + kakaoPlaceId,
                PlaceCategory.CAFE,
                "음식점 > 카페",
                null,
                "강원특별자치도 강릉시 창해로 1",
                null,
                new BigDecimal("128.12345678"),
                new BigDecimal("37.12345678"),
                "https://place.map.kakao.com/" + kakaoPlaceId,
                "",
                Set.of(),
                false,
                now);
    }

    private void registerAtCapacity(long plannerId,
            String kakaoPlaceId,
            CountDownLatch start,
            AtomicInteger succeeded,
            AtomicInteger full) {
        try {
            start.await();
            commandService.register(plannerId, command(kakaoPlaceId, PlaceCategory.CAFE, Set.of(), false));
            succeeded.incrementAndGet();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(interrupted);
        } catch (ApiException exception) {
            if (exception.errorCode() != PlaceLibraryErrorCode.LIBRARY_FULL) {
                throw exception;
            }
            full.incrementAndGet();
        }
    }

    private static void expectError(Runnable call, PlaceLibraryErrorCode errorCode) {
        assertThatThrownBy(call::run)
                .isInstanceOf(ApiException.class)
                .satisfies(exception -> assertThat(((ApiException) exception).errorCode()).isEqualTo(errorCode));
    }
}
