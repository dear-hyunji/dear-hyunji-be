package com.dearhyunji.planner.library.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.dearhyunji.planner.library.client.KakaoPlaceSnapshot;
import com.dearhyunji.planner.library.domain.PlaceLibraryItem;
import com.dearhyunji.planner.library.domain.PlaceVerificationStatus;
import com.dearhyunji.planner.library.repository.PlaceLibraryItemRepository;
import com.dearhyunji.planner.library.service.port.BusinessStatusVerifier;
import com.dearhyunji.planner.library.service.port.BusinessVerification;

/**
 * 장소함에 이미 있는 장소를 적재한 인허가데이터로 다시 확인한다. 등록·복원 때만 확인하므로, 인허가데이터를 처음 적재한 뒤
 * 기존 장소는 이 명령을 한 번 돌려야 배지가 바뀐다(deploy/README.md "인허가데이터 초기 적재").
 *
 * <p>영업 중 사업장과 매칭된(VERIFIED_OPEN) 장소만 PUBLIC_DATA_VERIFIED로 올린다. 미매칭·판단 불가·폐업·조회 실패로는
 * 배지를 내리거나 상태를 바꾸지 않는다(ADR-0005: 단순 미매칭·장애만으로 상태 변경 금지). 폐업으로 보이는 장소는 건수만 남기고,
 * SUSPECT_CLOSED 처리는 재검증 배치(ADR-0006 5절, F-LIB-03) 몫이다.
 *
 * <p>보관한 장소는 건너뛴다. 이미 같은 사업장으로 확인된 장소는 쓰지 않아(version을 올리지 않아) 편집 중인 화면과 부딪히지 않는다.
 */
@Service
public class PlaceLibraryRecheckService {

    private static final Logger log = LoggerFactory.getLogger(PlaceLibraryRecheckService.class);

    private final PlaceLibraryItemRepository repository;
    private final BusinessStatusVerifier verifier;
    private final TransactionTemplate writeTransaction;
    private final Clock clock;

    public PlaceLibraryRecheckService(PlaceLibraryItemRepository repository,
            BusinessStatusVerifier verifier,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this.repository = repository;
        this.verifier = verifier;
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    public Result recheckActive(boolean dryRun) {
        List<Long> ids = repository.findActiveIds();
        int verified = 0;
        int changed = 0;
        int closed = 0;
        int unavailable = 0;
        int conflicts = 0;
        for (Long id : ids) {
            PlaceLibraryItem item = repository.findById(id).orElse(null);
            if (item == null || item.isArchived()) {
                continue;
            }
            BusinessVerification verification = verifier.verify(snapshot(item));
            switch (verification.result()) {
                case VERIFIED_OPEN -> verified++;
                case CLOSED -> closed++;
                case UNAVAILABLE -> unavailable++;
                default -> { }
            }
            if (verification.result() != BusinessVerification.Result.VERIFIED_OPEN || !differs(item, verification)) {
                continue;
            }
            changed++;
            if (dryRun) {
                continue;
            }
            try {
                writeTransaction.executeWithoutResult(status -> repository.findById(id)
                        .filter(current -> !current.isArchived())
                        .ifPresent(current -> {
                            current.applyPublicDataCheck(true, verification.publicDataSource(),
                                    verification.publicDataId(), now());
                            repository.saveAndFlush(current);
                        }));
            } catch (ObjectOptimisticLockingFailureException conflict) {
                conflicts++;
            }
        }
        Result result = new Result(dryRun, ids.size(), verified, changed, closed, unavailable, conflicts);
        log.info("장소함 영업 상태 재확인 끝 {}", result);
        return result;
    }

    private static boolean differs(PlaceLibraryItem item, BusinessVerification verification) {
        return item.getVerificationStatus() != PlaceVerificationStatus.PUBLIC_DATA_VERIFIED
                || !Objects.equals(item.getPublicDataSource(), verification.publicDataSource())
                || !Objects.equals(item.getPublicDataId(), verification.publicDataId());
    }

    private static KakaoPlaceSnapshot snapshot(PlaceLibraryItem item) {
        return new KakaoPlaceSnapshot(item.getKakaoPlaceId(), item.getName(), item.getCategory(),
                item.getKakaoCategoryName(), item.getPhone(), item.getAddressName(), item.getRoadAddressName(),
                item.getLongitude(), item.getLatitude(), item.getPlaceUrl());
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }

    /**
     * @param places 확인한 보관 안 한 장소 수
     * @param verified 영업 중 사업장과 매칭된 수
     * @param changed PUBLIC_DATA_VERIFIED로 올린(dry-run이면 올릴) 수
     * @param closed 강한 일치가 모두 폐업인 수(바꾸지 않고 건수만)
     * @param unavailable 조회 실패로 건너뛴 수
     * @param conflicts 그사이 플래너가 고쳐 건너뛴 수
     */
    public record Result(boolean dryRun, int places, int verified, int changed, int closed, int unavailable,
            int conflicts) {
    }
}
