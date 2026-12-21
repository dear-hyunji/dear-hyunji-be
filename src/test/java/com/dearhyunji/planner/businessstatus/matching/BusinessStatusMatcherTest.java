package com.dearhyunji.planner.businessstatus.matching;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.dearhyunji.planner.businessstatus.domain.BusinessLicenseStatus;
import com.dearhyunji.planner.businessstatus.matching.BusinessStatusMatcher.Candidate;
import com.dearhyunji.planner.businessstatus.matching.BusinessStatusMatcher.Place;
import com.dearhyunji.planner.library.service.port.BusinessVerification;
import com.dearhyunji.planner.library.service.port.BusinessVerification.Result;

/** ADR-0006 4절 결과표를 줄마다 확인한다. 위도 0.0001도 ≈ 11m. */
class BusinessStatusMatcherTest {

    private static final double LAT = 37.75;
    private static final double LNG = 128.90;
    private static final String SOURCE = "LOCALDATA_GENERAL_RESTAURANT";

    private final BusinessStatusMatcher matcher = new BusinessStatusMatcher(new MatchingDistances(30, 50, 100));
    private final Place cafe = new Place("카페a", "창해로1", LAT, LNG);

    @Test
    void 후보가_없거나_상호가_전혀_안_맞으면_NO_MATCH() {
        assertThat(matcher.decide(cafe, List.of()).result()).isEqualTo(Result.NO_MATCH);
        assertThat(matcher.decide(cafe, List.of(row("n1", BusinessLicenseStatus.OPEN, "국밥집", "창해로1", 0)))
                .result()).isEqualTo(Result.NO_MATCH);
    }

    @Test
    void 강한_일치에_영업_중이_있으면_폐업_이력은_무시하고_가장_가까운_영업_행으로_확인한다() {
        BusinessVerification result = matcher.decide(cafe, List.of(
                row("closed", BusinessLicenseStatus.CLOSED, "카페a", "창해로1", 0),
                row("far-open", BusinessLicenseStatus.OPEN, "카페a", null, 2),
                row("near-open", BusinessLicenseStatus.OPEN, "카페a", null, 1)));

        assertThat(result).isEqualTo(BusinessVerification.verifiedOpen(SOURCE, "near-open"));
    }

    @Test
    void 좌표가_없어도_도로명_주소와_상호가_같으면_강한_일치다() {
        Candidate noCoordinates = new Candidate(SOURCE, "addr-only", BusinessLicenseStatus.OPEN, "카페a", "창해로1",
                null, null);

        assertThat(matcher.decide(cafe, List.of(noCoordinates)).result()).isEqualTo(Result.VERIFIED_OPEN);
    }

    @Test
    void 강한_일치가_폐업이어도_약한_일치에_영업_중이_하나면_확인_여럿이면_판단_불가() {
        Candidate closed = row("closed", BusinessLicenseStatus.CLOSED, "카페a", "창해로1", 0);

        assertThat(matcher.decide(cafe, List.of(closed,
                row("reopen", BusinessLicenseStatus.OPEN, "카페a본점", null, 2))))
                .isEqualTo(BusinessVerification.verifiedOpen(SOURCE, "reopen"));
        assertThat(matcher.decide(cafe, List.of(closed,
                row("r1", BusinessLicenseStatus.OPEN, "카페a본점", null, 2),
                row("r2", BusinessLicenseStatus.OPEN, "카페a2호점", null, 3))).result())
                .isEqualTo(Result.AMBIGUOUS);
    }

    @Test
    void 강한_일치가_모두_폐업이면_CLOSED() {
        assertThat(matcher.decide(cafe, List.of(
                row("c1", BusinessLicenseStatus.CLOSED, "카페a", "창해로1", 0),
                row("c2", BusinessLicenseStatus.CLOSED, "카페a", null, 1))).result())
                .isEqualTo(Result.CLOSED);
    }

    @Test
    void 강한_일치에_휴업이나_취소가_섞이면_AMBIGUOUS() {
        assertThat(matcher.decide(cafe, List.of(
                row("c1", BusinessLicenseStatus.CLOSED, "카페a", "창해로1", 0),
                row("o1", BusinessLicenseStatus.OTHER, "카페a", null, 1))).result())
                .isEqualTo(Result.AMBIGUOUS);
        assertThat(matcher.decide(cafe, List.of(
                row("s1", BusinessLicenseStatus.SUSPENDED, "카페a", "창해로1", 0))).result())
                .isEqualTo(Result.AMBIGUOUS);
    }

    @Test
    void 약한_일치만_있고_영업_중이_없으면_AMBIGUOUS로_두고_등록을_막지_않는다() {
        assertThat(matcher.decide(cafe, List.of(
                row("w1", BusinessLicenseStatus.CLOSED, "카페a본점", null, 2))).result())
                .isEqualTo(Result.AMBIGUOUS);
    }

    @Test
    void 거리_기준을_넘으면_일치가_아니다() {
        // 상호가 같아도 주소가 다르고 30m를 넘으면 강한 일치가 아니고, 50m를 넘는 포함 관계는 약한 일치도 아니다.
        assertThat(matcher.decide(cafe, List.of(
                row("same-name-40m", BusinessLicenseStatus.CLOSED, "카페a", "다른로9", 4))).result())
                .isEqualTo(Result.AMBIGUOUS);
        assertThat(matcher.decide(cafe, List.of(
                row("contains-60m", BusinessLicenseStatus.OPEN, "카페a본점", null, 6))).result())
                .isEqualTo(Result.NO_MATCH);
    }

    /** offset: 북쪽으로 offset × 0.0001도(약 11m). */
    private static Candidate row(String managementNo, BusinessLicenseStatus status, String name, String road,
            int offset) {
        return new Candidate(SOURCE, managementNo, status, name, road, LAT + offset * 0.0001, LNG);
    }
}
