package com.dearhyunji.planner.library.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.planner.library.client.KakaoPlaceSnapshot;
import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.OpeningHours;
import com.dearhyunji.planner.library.domain.PlaceLibraryErrorCode;
import com.dearhyunji.planner.library.domain.PlaceLibraryItem;
import com.dearhyunji.planner.library.repository.PlaceLibraryItemRepository;
import com.dearhyunji.planner.library.service.port.BusinessStatusVerifier;
import com.dearhyunji.planner.library.service.port.BusinessVerification;
import com.dearhyunji.planner.library.service.port.PlaceSelectionVerifier;
import com.dearhyunji.planner.profile.service.port.LibraryRegistrationLocker;

@Service
public class PlaceLibraryCommandService {

    public static final long MAX_ACTIVE_PLACES = 300;

    private static final String DUPLICATE_PLACE_CONSTRAINT = "uk_place_library_items_planner_kakao";

    private final PlaceLibraryItemRepository repository;
    private final LibraryRegistrationLocker registrationLocker;
    private final PlaceSelectionVerifier placeSelectionVerifier;
    private final BusinessStatusVerifier businessStatusVerifier;
    private final TransactionTemplate writeTransaction;
    private final Clock clock;

    public PlaceLibraryCommandService(PlaceLibraryItemRepository repository,
            LibraryRegistrationLocker registrationLocker,
            PlaceSelectionVerifier placeSelectionVerifier,
            BusinessStatusVerifier businessStatusVerifier,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this.repository = repository;
        this.registrationLocker = registrationLocker;
        this.placeSelectionVerifier = placeSelectionVerifier;
        this.businessStatusVerifier = businessStatusVerifier;
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /** 토큰 검증은 외부 호출 없이 서명만 확인하므로 DB 트랜잭션·용량 잠금 전에 끝난다. */
    public PlaceLibrarySnapshot register(long plannerId, String placeToken, String memo,
            Set<ClosedDay> closedDays, boolean operatingInfoConfirmed) {
        return register(plannerId, placeToken, memo, closedDays, Map.of(), operatingInfoConfirmed);
    }

    public PlaceLibrarySnapshot register(long plannerId, String placeToken, String memo,
            Set<ClosedDay> closedDays, Map<ClosedDay, OpeningHours> openingHours, boolean operatingInfoConfirmed) {
        KakaoPlaceSnapshot place = placeSelectionVerifier.verify(placeToken);
        return register(plannerId, new PlaceRegistrationCommand(
                place.kakaoPlaceId(), place.name(), place.category(), place.kakaoCategoryName(), place.phone(),
                place.addressName(), place.roadAddressName(), place.longitude(), place.latitude(), place.placeUrl(),
                memo, closedDays, openingHours, operatingInfoConfirmed));
    }

    /**
     * 영업 상태 확인은 로컬 적재 테이블만 읽으므로 쓰기 트랜잭션·용량 잠금 전에 끝낸다(잠금을 짧게 유지).
     * 강한 일치가 모두 폐업이면 신규 등록과 보관 해제 복원을 422로 거절한다 (ADR-0005 3절, ADR-0006 4절).
     */
    public PlaceLibrarySnapshot register(long plannerId, PlaceRegistrationCommand command) {
        validate(command.memo(), command.closedDays(), command.openingHours(), command.operatingInfoConfirmed());
        BusinessVerification verification = businessStatusVerifier.verify(new KakaoPlaceSnapshot(
                command.kakaoPlaceId(), command.name(), command.category(), command.kakaoCategoryName(),
                command.phone(), command.addressName(), command.roadAddressName(), command.longitude(),
                command.latitude(), command.placeUrl()));
        if (verification.result() == BusinessVerification.Result.CLOSED) {
            throw new ApiException(PlaceLibraryErrorCode.PLACE_CLOSED);
        }
        try {
            return writeTransaction.execute(status -> registerInTransaction(plannerId, command, verification));
        } catch (DataIntegrityViolationException violation) {
            if (isDuplicatePlace(violation)) {
                throw new ApiException(PlaceLibraryErrorCode.DUPLICATE_PLACE);
            }
            throw violation;
        }
    }

    /**
     * 클라이언트가 마지막으로 읽은 version과 다르면 다른 탭·기기의 변경을 덮어쓰지 않도록 409로 거절한다.
     * 확인 직후 다른 트랜잭션이 끼어들면 JPA @Version flush가 같은 409로 막는다.
     */
    public PlaceLibrarySnapshot update(long plannerId, long placeId, long expectedVersion, PlaceUpdateCommand command) {
        validate(command.memo(), command.closedDays(), command.openingHours(), command.operatingInfoConfirmed());
        try {
            return writeTransaction.execute(status -> {
                PlaceLibraryItem item = activeOwned(placeId, plannerId, expectedVersion);
                item.updateOperatingInfo(command.memo(), command.closedDays(), command.openingHours(),
                        command.operatingInfoConfirmed(), now());
                return PlaceLibrarySnapshot.from(repository.saveAndFlush(item));
            });
        } catch (ObjectOptimisticLockingFailureException conflict) {
            throw new ApiException(PlaceLibraryErrorCode.PLACE_UPDATE_CONFLICT);
        }
    }

    public void archive(long plannerId, long placeId, long expectedVersion) {
        try {
            writeTransaction.executeWithoutResult(status -> {
                PlaceLibraryItem item = activeOwned(placeId, plannerId, expectedVersion);
                item.archive(now());
                repository.saveAndFlush(item);
            });
        } catch (ObjectOptimisticLockingFailureException conflict) {
            throw new ApiException(PlaceLibraryErrorCode.PLACE_UPDATE_CONFLICT);
        }
    }

    private PlaceLibrarySnapshot registerInTransaction(long plannerId, PlaceRegistrationCommand command,
            BusinessVerification verification) {
        boolean checked = verification.result() != BusinessVerification.Result.UNAVAILABLE;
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
            existing.updateOperatingInfo(command.memo(), command.closedDays(), command.openingHours(),
                    command.operatingInfoConfirmed(), now);
            existing.restore(now);
            existing.applyPublicDataCheck(checked, verification.publicDataSource(), verification.publicDataId(), now);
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
                command.openingHours(),
                command.operatingInfoConfirmed(),
                now);
        created.applyPublicDataCheck(checked, verification.publicDataSource(), verification.publicDataId(), now);
        return PlaceLibrarySnapshot.from(repository.saveAndFlush(created));
    }

    private void ensureCapacity(long plannerId) {
        if (repository.countByPlannerIdAndArchivedAtIsNull(plannerId) >= MAX_ACTIVE_PLACES) {
            throw new ApiException(PlaceLibraryErrorCode.LIBRARY_FULL);
        }
    }

    private PlaceLibraryItem activeOwned(long placeId, long plannerId, long expectedVersion) {
        PlaceLibraryItem item = repository.findByIdAndPlannerIdAndArchivedAtIsNull(placeId, plannerId)
                .orElseThrow(() -> new ApiException(PlaceLibraryErrorCode.LIBRARY_PLACE_NOT_FOUND));
        if (item.getVersion() != expectedVersion) {
            throw new ApiException(PlaceLibraryErrorCode.PLACE_UPDATE_CONFLICT);
        }
        return item;
    }

    /** 장소 중복 UNIQUE 위반만 DUPLICATE_PLACE로 바꾸고, FK·CHECK 위반 등은 숨기지 않고 그대로 올린다. */
    static boolean isDuplicatePlace(DataIntegrityViolationException exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof org.hibernate.exception.ConstraintViolationException violation
                    && violation.getConstraintName() != null
                    && violation.getConstraintName().toLowerCase(Locale.ROOT).contains(DUPLICATE_PLACE_CONSTRAINT)) {
                return true;
            }
        }
        return false;
    }

    /** 영업 시간은 운영 정보를 확인했을 때만 받는다. 정기 휴무 요일에 적은 시간은 저장할 때 버린다. */
    private static void validate(String memo, Set<?> closedDays, Map<ClosedDay, OpeningHours> openingHours,
            boolean confirmed) {
        if (memo == null || memo.length() > PlaceLibraryItem.MAX_MEMO_LENGTH) {
            throw new ApiException(PlaceLibraryErrorCode.MEMO_TOO_LONG);
        }
        if (!confirmed && closedDays != null && !closedDays.isEmpty()) {
            throw new ApiException(PlaceLibraryErrorCode.INVALID_CLOSED_DAYS);
        }
        if (!confirmed && openingHours != null && !openingHours.isEmpty()) {
            throw new ApiException(PlaceLibraryErrorCode.INVALID_OPENING_HOURS);
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }
}
