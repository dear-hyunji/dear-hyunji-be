package com.dearhyunji.planner.library.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.planner.library.domain.LibraryPlaceStatus;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.library.repository.PlaceLibraryItemRepository;

@Service
public class PlaceLibraryQueryService {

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
}
