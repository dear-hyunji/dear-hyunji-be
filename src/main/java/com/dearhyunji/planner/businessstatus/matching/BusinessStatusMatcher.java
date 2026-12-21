package com.dearhyunji.planner.businessstatus.matching;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.dearhyunji.planner.businessstatus.domain.BusinessLicenseStatus;
import com.dearhyunji.planner.library.service.port.BusinessVerification;
import com.dearhyunji.planner.library.service.port.BusinessVerification.Result;

/**
 * 후보 인허가 행으로 결과를 정한다 (ADR-0006 4절 결과표). DB·외부 호출 없이 판정만 한다.
 * UNAVAILABLE(1번)은 조회 실패라 호출하는 쪽이 정한다.
 */
public final class BusinessStatusMatcher {

    /** 비슷한 이름으로 인정하는 유사도 하한. "스타벅스강남점"과 "스타벅스역삼점"(0.5)은 넘지 못한다. */
    static final double SIMILAR_NAME_THRESHOLD = 0.6;
    /** 비슷한 이름 1등이 2등보다 이만큼은 높아야 고른다. */
    static final double SIMILAR_NAME_MARGIN = 0.1;

    private final MatchingDistances distances;

    public BusinessStatusMatcher(MatchingDistances distances) {
        this.distances = distances;
    }

    public BusinessVerification decide(Place place, List<Candidate> candidates) {
        List<Scored> strong = new ArrayList<>();
        List<Scored> weak = new ArrayList<>();
        List<Scored> similar = new ArrayList<>();
        for (Candidate candidate : candidates) {
            Scored scored = score(place, candidate);
            if (scored.strong()) {
                strong.add(scored);
            } else if (scored.weak()) {
                weak.add(scored);
            } else if (scored.similarity() >= SIMILAR_NAME_THRESHOLD) {
                similar.add(scored);
            }
        }

        // 2. 강한 일치 중 영업 중이 하나라도 있으면 폐업 이력은 무시하고 가장 가까운 영업 행으로 확인
        List<Scored> strongOpen = withStatus(strong, BusinessLicenseStatus.OPEN);
        if (!strongOpen.isEmpty()) {
            return verified(closest(strongOpen));
        }
        // 3. 약한 일치 중 영업 중: 한 사업장으로 좁혀지면 확인, 아니면 판단 불가. 강한 일치가 폐업이어도 거절하지 않는다.
        List<Scored> weakOpen = withStatus(weak, BusinessLicenseStatus.OPEN);
        if (!weakOpen.isEmpty()) {
            return oneBusiness(weakOpen)
                    .map(BusinessStatusMatcher::verified)
                    .orElseGet(() -> BusinessVerification.of(Result.AMBIGUOUS));
        }
        // 강한·약한 일치가 하나도 없을 때만 이름 유사도를 본다. 폐업한 강한·약한 일치가 있으면 그 사업장으로 보고
        // 같은 자리의 비슷한 이름 영업 행으로 확인하지 않는다.
        if (strong.isEmpty() && weak.isEmpty()) {
            // 4. 같은 도로명 주소(또는 30m 안)에서 이름이 충분히 비슷한 영업 행이 하나로 좁혀짐
            // 5. 그 밖: 후보가 없거나, 있어도 상호가 안 맞음
            return mostSimilarOpen(similar)
                    .map(BusinessStatusMatcher::verified)
                    .orElseGet(() -> BusinessVerification.of(Result.NO_MATCH));
        }
        // 6. 강한 일치가 모두 폐업
        if (!strong.isEmpty() && strong.stream().allMatch(s -> s.candidate().status() == BusinessLicenseStatus.CLOSED)) {
            return BusinessVerification.of(Result.CLOSED);
        }
        // 7. 강한 일치에 휴업·취소 등이 있음 / 8. 약한 일치만 있고 영업 중이 없음
        return BusinessVerification.of(Result.AMBIGUOUS);
    }

    private Scored score(Place place, Candidate candidate) {
        boolean sameRoad = place.normalizedRoadAddress() != null
                && place.normalizedRoadAddress().equals(candidate.normalizedRoadAddress());
        Double meters = place.hasCoordinates() && candidate.hasCoordinates()
                ? GeoDistance.meters(place.latitude(), place.longitude(), candidate.latitude(), candidate.longitude())
                : null;
        boolean near = sameRoad || (meters != null && meters <= distances.strongMeters());
        boolean sameName = !place.normalizedName().isEmpty()
                && place.normalizedName().equals(candidate.normalizedName());
        boolean strong = sameName && near;
        boolean weak = !strong && meters != null && meters <= distances.weakMeters()
                && BusinessNames.oneContainsOther(place.normalizedName(), candidate.normalizedName());
        double similarity = near
                ? Math.max(BusinessNames.similarity(place.normalizedName(), candidate.normalizedName()),
                        BusinessNames.similarity(place.normalizedFullName(), candidate.normalizedFullName()))
                : 0;
        return new Scored(candidate, meters, sameRoad, strong, weak, similarity);
    }

    /**
     * 영업 중인 약한 일치가 한 사업장인지 본다. 같은 상호 행이 여럿(층·호별 인허가, 옆 건물 분점)이면 가장 가까운 행,
     * 상호가 여럿이면 도로명 주소까지 같은 상호가 하나일 때만 그 상호를 고른다.
     */
    private static Optional<Scored> oneBusiness(List<Scored> open) {
        Optional<Scored> byName = closestIfOneName(open);
        if (byName.isPresent()) {
            return byName;
        }
        return closestIfOneName(open.stream().filter(Scored::sameRoad).toList());
    }

    private static Optional<Scored> closestIfOneName(List<Scored> scored) {
        if (scored.isEmpty() || scored.stream().map(s -> s.candidate().normalizedName()).distinct().count() != 1) {
            return Optional.empty();
        }
        return Optional.of(closest(scored));
    }

    /**
     * 상호별로 가장 비슷한 행을 모아 1등이 영업 중이고 2등보다 확실히 높을 때만 고른다.
     * 1등이 폐업이면 고르지 않는다(같은 자리 다른 가게의 영업 행으로 확인하지 않게).
     */
    private static Optional<Scored> mostSimilarOpen(List<Scored> similar) {
        Map<String, Scored> bestByName = new LinkedHashMap<>();
        for (Scored scored : similar) {
            bestByName.merge(scored.candidate().normalizedName(), scored, BusinessStatusMatcher::better);
        }
        List<Scored> ranked = bestByName.values().stream()
                .sorted(Comparator.comparingDouble(Scored::similarity).reversed())
                .toList();
        if (ranked.isEmpty() || ranked.getFirst().candidate().status() != BusinessLicenseStatus.OPEN) {
            return Optional.empty();
        }
        if (ranked.size() > 1 && ranked.get(1).similarity() > ranked.getFirst().similarity() - SIMILAR_NAME_MARGIN) {
            return Optional.empty();
        }
        return Optional.of(ranked.getFirst());
    }

    /** 같은 상호 안에서는 영업 중, 그다음 가까운 행. */
    private static Scored better(Scored a, Scored b) {
        boolean aOpen = a.candidate().status() == BusinessLicenseStatus.OPEN;
        boolean bOpen = b.candidate().status() == BusinessLicenseStatus.OPEN;
        if (aOpen != bOpen) {
            return aOpen ? a : b;
        }
        return closest(List.of(a, b));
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

    /**
     * 카카오 장소를 정규화한 값.
     *
     * @param normalizedFullName 괄호 안 내용을 남긴 정규화 상호. 이름 유사도에만 쓴다.
     */
    public record Place(String normalizedName, String normalizedFullName, String normalizedRoadAddress,
            Double latitude, Double longitude) {

        public Place(String normalizedName, String normalizedRoadAddress, Double latitude, Double longitude) {
            this(normalizedName, normalizedName, normalizedRoadAddress, latitude, longitude);
        }

        boolean hasCoordinates() {
            return latitude != null && longitude != null;
        }
    }

    /**
     * 적재된 인허가 행을 정규화한 값.
     *
     * @param normalizedFullName 괄호 안 내용을 남긴 정규화 상호. 이름 유사도에만 쓴다.
     */
    public record Candidate(String source, String managementNo, BusinessLicenseStatus status, String normalizedName,
            String normalizedFullName, String normalizedRoadAddress, Double latitude, Double longitude) {

        public Candidate(String source, String managementNo, BusinessLicenseStatus status, String normalizedName,
                String normalizedRoadAddress, Double latitude, Double longitude) {
            this(source, managementNo, status, normalizedName, normalizedName, normalizedRoadAddress, latitude,
                    longitude);
        }

        boolean hasCoordinates() {
            return latitude != null && longitude != null;
        }
    }

    private record Scored(Candidate candidate, Double meters, boolean sameRoad, boolean strong, boolean weak,
            double similarity) {
    }
}
