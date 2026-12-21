package com.dearhyunji.planner.businessstatus.matching;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.dearhyunji.planner.businessstatus.domain.BusinessLicenseStatus;
import com.dearhyunji.planner.library.service.port.BusinessVerification;
import com.dearhyunji.planner.library.service.port.BusinessVerification.Result;

/**
 * 후보 인허가 행으로 결과를 정한다 (ADR-0006 4절 결과표). DB·외부 호출 없이 판정만 한다.
 * UNAVAILABLE(1번)은 조회 실패라 호출하는 쪽이 정한다.
 */
public final class BusinessStatusMatcher {

    private final MatchingDistances distances;

    public BusinessStatusMatcher(MatchingDistances distances) {
        this.distances = distances;
    }

    public BusinessVerification decide(Place place, List<Candidate> candidates) {
        List<Scored> strong = new ArrayList<>();
        List<Scored> weak = new ArrayList<>();
        for (Candidate candidate : candidates) {
            Scored scored = score(place, candidate);
            if (scored.strong()) {
                strong.add(scored);
            } else if (scored.weak()) {
                weak.add(scored);
            }
        }

        // 2. 후보가 없거나, 있어도 강한·약한 일치가 하나도 없음
        if (strong.isEmpty() && weak.isEmpty()) {
            return BusinessVerification.of(Result.NO_MATCH);
        }
        // 3. 강한 일치 중 영업 중이 하나라도 있으면 폐업 이력은 무시하고 가장 가까운 영업 행으로 확인
        List<Scored> strongOpen = withStatus(strong, BusinessLicenseStatus.OPEN);
        if (!strongOpen.isEmpty()) {
            return verified(closest(strongOpen));
        }
        // 4. 약한 일치 중 영업 중: 1건이면 확인, 여럿이면 판단 불가. 강한 일치가 폐업이어도 거절하지 않는다.
        List<Scored> weakOpen = withStatus(weak, BusinessLicenseStatus.OPEN);
        if (weakOpen.size() == 1) {
            return verified(weakOpen.getFirst());
        }
        if (weakOpen.size() > 1) {
            return BusinessVerification.of(Result.AMBIGUOUS);
        }
        // 5. 강한 일치가 모두 폐업
        if (!strong.isEmpty() && strong.stream().allMatch(s -> s.candidate().status() == BusinessLicenseStatus.CLOSED)) {
            return BusinessVerification.of(Result.CLOSED);
        }
        // 6. 강한 일치에 휴업·취소 등이 있음 / 7. 약한 일치만 있고 영업 중이 없음
        return BusinessVerification.of(Result.AMBIGUOUS);
    }

    private Scored score(Place place, Candidate candidate) {
        boolean sameRoad = place.normalizedRoadAddress() != null
                && place.normalizedRoadAddress().equals(candidate.normalizedRoadAddress());
        Double meters = place.hasCoordinates() && candidate.hasCoordinates()
                ? GeoDistance.meters(place.latitude(), place.longitude(), candidate.latitude(), candidate.longitude())
                : null;
        boolean sameName = !place.normalizedName().isEmpty()
                && place.normalizedName().equals(candidate.normalizedName());
        boolean strong = sameName && (sameRoad || (meters != null && meters <= distances.strongMeters()));
        boolean weak = !strong && meters != null && meters <= distances.weakMeters()
                && BusinessNames.oneContainsOther(place.normalizedName(), candidate.normalizedName());
        return new Scored(candidate, meters, strong, weak);
    }

    private static List<Scored> withStatus(List<Scored> scored, BusinessLicenseStatus status) {
        return scored.stream().filter(s -> s.candidate().status() == status).toList();
    }

    private static Scored closest(List<Scored> scored) {
        return scored.stream()
                .min(Comparator.comparing(Scored::meters, Comparator.nullsLast(Comparator.naturalOrder())))
                .orElseThrow();
    }

    private static BusinessVerification verified(Scored scored) {
        return BusinessVerification.verifiedOpen(scored.candidate().source(), scored.candidate().managementNo());
    }

    /** 카카오 장소를 정규화한 값. */
    public record Place(String normalizedName, String normalizedRoadAddress, Double latitude, Double longitude) {

        boolean hasCoordinates() {
            return latitude != null && longitude != null;
        }
    }

    /** 적재된 인허가 행을 정규화한 값. */
    public record Candidate(String source, String managementNo, BusinessLicenseStatus status, String normalizedName,
            String normalizedRoadAddress, Double latitude, Double longitude) {

        boolean hasCoordinates() {
            return latitude != null && longitude != null;
        }
    }

    private record Scored(Candidate candidate, Double meters, boolean strong, boolean weak) {
    }
}
