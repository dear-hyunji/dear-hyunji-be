package com.dearhyunji.planner.library.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.planner.library.domain.PlaceLibraryErrorCode;
import com.dearhyunji.planner.library.domain.PlaceLibraryItem;
import com.dearhyunji.planner.library.repository.PlaceLibraryItemRepository;
import com.dearhyunji.planner.profile.service.port.LibraryRegistrationLocker;

@Service
public class PlaceLibraryCommandService {

    public static final long MAX_ACTIVE_PLACES = 300;

    private final PlaceLibraryItemRepository repository;
    private final LibraryRegistrationLocker registrationLocker;
    private final TransactionTemplate writeTransaction;
    private final Clock clock;

    public PlaceLibraryCommandService(PlaceLibraryItemRepository repository,
            LibraryRegistrationLocker registrationLocker,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this.repository = repository;
        this.registrationLocker = registrationLocker;
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    public PlaceLibrarySnapshot register(long plannerId, PlaceRegistrationCommand command) {
        validate(command.memo(), command.closedDays(), command.operatingInfoConfirmed());
        try {
            return writeTransaction.execute(status -> registerInTransaction(plannerId, command));
        } catch (DataIntegrityViolationException duplicated) {
            throw new ApiException(PlaceLibraryErrorCode.DUPLICATE_PLACE);
        }
    }

    public PlaceLibrarySnapshot update(long plannerId, long placeId, PlaceUpdateCommand command) {
        validate(command.memo(), command.closedDays(), command.operatingInfoConfirmed());
        try {
            return writeTransaction.execute(status -> {
                PlaceLibraryItem item = activeOwned(placeId, plannerId);
                item.updateMemoAndClosedDays(
                        command.memo(), command.closedDays(), command.operatingInfoConfirmed(), now());
                return PlaceLibrarySnapshot.from(repository.saveAndFlush(item));
            });
        } catch (ObjectOptimisticLockingFailureException conflict) {
            throw new ApiException(PlaceLibraryErrorCode.PLACE_UPDATE_CONFLICT);
        }
    }

    public void archive(long plannerId, long placeId) {
        try {
            writeTransaction.executeWithoutResult(status -> {
                PlaceLibraryItem item = activeOwned(placeId, plannerId);
                item.archive(now());
                repository.saveAndFlush(item);
            });
        } catch (ObjectOptimisticLockingFailureException conflict) {
            throw new ApiException(PlaceLibraryErrorCode.PLACE_UPDATE_CONFLICT);
        }
    }

    private PlaceLibrarySnapshot registerInTransaction(long plannerId, PlaceRegistrationCommand command) {
        registrationLocker.lockForLibraryRegistration(plannerId);
        PlaceLibraryItem existing = repository
                .findByPlannerIdAndKakaoPlaceId(plannerId, command.kakaoPlaceId())
                .orElse(null);
        if (existing != null && !existing.isArchived()) {
            throw new ApiException(PlaceLibraryErrorCode.DUPLICATE_PLACE);
        }
        ensureCapacity(plannerId);
        LocalDateTime now = now();
        if (existing != null) {
            existing.refreshKakaoSnapshot(
                    command.name(), command.category(), command.kakaoCategoryName(), command.phone(),
                    command.addressName(), command.roadAddressName(), command.longitude(), command.latitude(),
                    command.placeUrl(), now);
            existing.updateMemoAndClosedDays(
                    command.memo(), command.closedDays(), command.operatingInfoConfirmed(), now);
            existing.restore(now);
            return PlaceLibrarySnapshot.from(repository.saveAndFlush(existing));
        }
        PlaceLibraryItem created = PlaceLibraryItem.register(
                plannerId,
                command.kakaoPlaceId(),
                command.name(),
                command.category(),
                command.kakaoCategoryName(),
                command.phone(),
                command.addressName(),
                command.roadAddressName(),
                command.longitude(),
                command.latitude(),
                command.placeUrl(),
                command.memo(),
                command.closedDays(),
                command.operatingInfoConfirmed(),
                now);
        return PlaceLibrarySnapshot.from(repository.saveAndFlush(created));
    }

    private void ensureCapacity(long plannerId) {
        if (repository.countByPlannerIdAndArchivedAtIsNull(plannerId) >= MAX_ACTIVE_PLACES) {
            throw new ApiException(PlaceLibraryErrorCode.LIBRARY_FULL);
        }
    }

    private PlaceLibraryItem activeOwned(long placeId, long plannerId) {
        return repository.findByIdAndPlannerIdAndArchivedAtIsNull(placeId, plannerId)
                .orElseThrow(() -> new ApiException(PlaceLibraryErrorCode.LIBRARY_PLACE_NOT_FOUND));
    }

    private static void validate(String memo, Set<?> closedDays, boolean confirmed) {
        if (memo == null || memo.length() > PlaceLibraryItem.MAX_MEMO_LENGTH) {
            throw new ApiException(PlaceLibraryErrorCode.MEMO_TOO_LONG);
        }
        if (!confirmed && closedDays != null && !closedDays.isEmpty()) {
            throw new ApiException(PlaceLibraryErrorCode.INVALID_CLOSED_DAYS);
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }
}
