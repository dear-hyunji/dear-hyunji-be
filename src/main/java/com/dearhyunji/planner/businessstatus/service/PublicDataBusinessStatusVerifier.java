package com.dearhyunji.planner.businessstatus.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Component;

import com.dearhyunji.planner.businessstatus.domain.PublicBusinessLicense;
import com.dearhyunji.planner.businessstatus.domain.PublicBusinessSource;
import com.dearhyunji.planner.businessstatus.matching.BusinessNames;
import com.dearhyunji.planner.businessstatus.matching.BusinessStatusMatcher;
import com.dearhyunji.planner.businessstatus.matching.BusinessStatusMatcher.Candidate;
import com.dearhyunji.planner.businessstatus.matching.GeoDistance;
import com.dearhyunji.planner.businessstatus.matching.MatchingDistances;
import com.dearhyunji.planner.businessstatus.matching.RoadAddresses;
import com.dearhyunji.planner.businessstatus.repository.PublicBusinessLicenseRepository;
import com.dearhyunji.planner.library.client.KakaoPlaceSnapshot;
import com.dearhyunji.planner.library.service.port.BusinessStatusVerifier;
import com.dearhyunji.planner.library.service.port.BusinessVerification;
import com.dearhyunji.planner.library.service.port.BusinessVerification.Result;

/**
 * 로컬에 적재한 인허가데이터로 카카오 장소의 영업 상태를 확인한다 (ADR-0006).
 * 외부 API는 부르지 않는다. 조회가 실패하면 등록을 막지 않도록 UNAVAILABLE을 돌려준다.
 * 이 클래스에는 트랜잭션을 걸지 않는다: 조회 실패를 잡아 UNAVAILABLE로 바꿀 때 바깥 트랜잭션이 rollback-only가 되지 않게 한다.
 */
@Component
@EnableConfigurationProperties(MatchingDistances.class)
public class PublicDataBusinessStatusVerifier implements BusinessStatusVerifier {

    private static final Logger log = LoggerFactory.getLogger(PublicDataBusinessStatusVerifier.class);

    private final PublicBusinessLicenseRepository repository;
    private final MatchingDistances distances;
    private final BusinessStatusMatcher matcher;

    public PublicDataBusinessStatusVerifier(PublicBusinessLicenseRepository repository, MatchingDistances distances) {
        this.repository = repository;
        this.distances = distances;
        this.matcher = new BusinessStatusMatcher(distances);
    }

    @Override
    public BusinessVerification verify(KakaoPlaceSnapshot place) {
        List<String> sources = PublicBusinessSource.valuesFor(place.category());
        if (sources.isEmpty()) {
            return BusinessVerification.of(Result.NO_MATCH);
        }
        String road = RoadAddresses.normalize(place.roadAddressName());
        double latitude = place.latitude().doubleValue();
        double longitude = place.longitude().doubleValue();
        double latDelta = GeoDistance.latitudeDelta(distances.candidateMeters());
        double lngDelta = GeoDistance.longitudeDelta(distances.candidateMeters(), latitude);

        List<PublicBusinessLicense> rows;
        try {
            rows = repository.findCandidates(sources, road,
                    decimal(latitude - latDelta), decimal(latitude + latDelta),
                    decimal(longitude - lngDelta), decimal(longitude + lngDelta));
        } catch (DataAccessException failure) {
            log.warn("공공데이터 영업 상태 조회 실패, KAKAO_ONLY로 처리: kakaoPlaceId={}", place.kakaoPlaceId(), failure);
            return BusinessVerification.of(Result.UNAVAILABLE);
        }

        // 상호는 저장된 normalized_name 대신 원래 상호에서 다시 정규화한다. 정규화 규칙이 바뀌어도 다시 적재할 필요가 없다.
        List<Candidate> candidates = rows.stream()
                .map(row -> new Candidate(row.getSource(), row.getManagementNo(), row.getStatus(),
                        BusinessNames.normalize(row.getBusinessName()),
                        BusinessNames.normalizeKeepingBrackets(row.getBusinessName()),
                        row.getNormalizedRoadAddress(),
                        row.getLatitude() == null ? null : row.getLatitude().doubleValue(),
                        row.getLongitude() == null ? null : row.getLongitude().doubleValue()))
                .toList();
        return matcher.decide(new BusinessStatusMatcher.Place(BusinessNames.normalize(place.name()),
                BusinessNames.normalizeKeepingBrackets(place.name()), road, latitude, longitude), candidates);
    }

    private static BigDecimal decimal(double value) {
        return BigDecimal.valueOf(value).setScale(8, RoundingMode.HALF_UP);
    }
}
