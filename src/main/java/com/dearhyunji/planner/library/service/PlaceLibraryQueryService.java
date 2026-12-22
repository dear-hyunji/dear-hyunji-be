package com.dearhyunji.planner.library.service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.planner.library.domain.ClosedDaysSource;
import com.dearhyunji.planner.library.domain.LibraryPlaceStatus;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.library.domain.PlaceLibraryErrorCode;
import com.dearhyunji.planner.library.domain.PlaceLibraryItem;
import com.dearhyunji.planner.library.repository.PlaceLibraryItemRepository;
import com.dearhyunji.planner.library.service.port.OwnedPlaceReader;
import com.dearhyunji.planner.library.service.port.OwnedPlaceSnapshot;
import com.dearhyunji.planner.library.service.port.RecommendablePlace;
import com.dearhyunji.planner.library.service.port.RecommendablePlaceReader;

@Service
public class PlaceLibraryQueryService implements OwnedPlaceReader, RecommendablePlaceReader {

    private final PlaceLibraryItemRepository repository;

    public PlaceLibraryQueryService(PlaceLibraryItemRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<PlaceLibrarySnapshot> activePlaces(
            long plannerId, PlaceCategory category, LibraryPlaceStatus status) {
        return repository.findAllActive(plannerId, category, status).stream()
                .map(PlaceLibrarySnapshot::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public long activeCount(long plannerId) {
        return repository.countByPlannerIdAndArchivedAtIsNull(plannerId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OwnedPlaceSnapshot> getOwnedActivePlaces(long plannerId, List<Long> libraryPlaceIds) {
        Objects.requireNonNull(libraryPlaceIds, "libraryPlaceIds");
        if (libraryPlaceIds.isEmpty()) {
            return List.of();
        }
        // 제안서에서 같은 장소를 여러 날에 쓸 수 있어 중복 ID는 한 번만 조회하고 응답에서는 요청 자리마다 채운다.
        Set<Long> distinctIds = new LinkedHashSet<>(libraryPlaceIds);
        if (distinctIds.contains(null)) {
            throw new ApiException(PlaceLibraryErrorCode.LIBRARY_PLACE_NOT_FOUND);
        }
        Map<Long, PlaceLibraryItem> found = repository
                .findByPlannerIdAndIdInAndArchivedAtIsNull(plannerId, distinctIds).stream()
                .collect(Collectors.toMap(PlaceLibraryItem::getId, Function.identity()));
        // 타인 소유·보관 해제·없는 장소는 구분하지 않고 전체 실패시켜 다른 플래너 장소의 존재를 드러내지 않는다.
        if (found.size() != distinctIds.size()) {
            throw new ApiException(PlaceLibraryErrorCode.LIBRARY_PLACE_NOT_FOUND);
        }
        return libraryPlaceIds.stream()
                .map(id -> toOwnedSnapshot(found.get(id)))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<RecommendablePlace> findRecommendablePlaces(long plannerId) {
        return repository.findAllActive(plannerId, null, LibraryPlaceStatus.OPEN).stream()
                .map(item -> new RecommendablePlace(
                        item.getId(),
                        item.getName(),
                        item.getCategory(),
                        item.getKakaoCategoryName(),
                        item.getMemo(),
                        item.getAddressName(),
                        item.getRoadAddressName(),
                        item.getClosedDays(),
                        item.getClosedDaysSource() == ClosedDaysSource.PLANNER_CONFIRMED,
                        item.getClosedDaysCheckedAt()))
                .toList();
    }

    private static OwnedPlaceSnapshot toOwnedSnapshot(PlaceLibraryItem item) {
        return new OwnedPlaceSnapshot(
                item.getId(),
                item.getKakaoPlaceId(),
                item.getName(),
                item.getCategory(),
                item.getAddressName(),
                item.getRoadAddressName(),
                item.getLongitude(),
                item.getLatitude(),
                item.getPhone(),
                item.getPlaceUrl(),
                item.getClosedDays(),
                item.getClosedDaysSource(),
                item.getClosedDaysCheckedAt(),
                item.getStatus(),
                item.getVerificationStatus(),
                item.getPublicDataCheckedAt(),
                item.getOpeningHours());
    }
}
