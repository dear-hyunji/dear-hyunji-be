package com.dearhyunji.planner.businessstatus.matching;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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

    @Test
    void 같은_상호_행이_여럿이면_한_사업장으로_보고_가장_가까운_영업_행으로_확인한다() {
        // 원조호수삼계탕은 옆 건물마다 인허가가 따로 있다(2026-12-22 서버 데이터).
        Place place = kakao("원조호수삼계탕 본점", "도림로276");

        assertThat(matcher.decide(place, List.of(
                license("far", BusinessLicenseStatus.OPEN, "원조호수삼계탕", "도림로274-1", 1),
                license("near", BusinessLicenseStatus.OPEN, "원조호수삼계탕", "도림로276", 0),
                license("next", BusinessLicenseStatus.OPEN, "원조호수삼계탕", "도림로278-2", 1))))
                .isEqualTo(BusinessVerification.verifiedOpen(SOURCE, "near"));
    }

    @Test
    void 약한_일치_상호가_여럿이면_도로명_주소까지_같은_상호를_고른다() {
        Place place = kakao("맨홀커피 웨스턴책방점", "영등포로27길24");

        assertThat(matcher.decide(place, List.of(
                license("book", BusinessLicenseStatus.OPEN, "맨홀커피 웨스턴책방", "영등포로27길24", 0),
                license("western", BusinessLicenseStatus.OPEN, "맨홀커피 웨스턴", "영등포로27길26", 0))))
                .isEqualTo(BusinessVerification.verifiedOpen(SOURCE, "book"));
    }

    @ParameterizedTest(name = "{0} ↔ {1}")
    @CsvSource({
            "메가MGC커피 상왕십리역점, 메가엠지씨커피 상왕십리역점",
            "스타벅스 강북구청사거리점, 스타벅스커피 강북구청 사거리점",
            "설빙 서울동대문장안점, 설빙 장안점",
            "아마스빈 은행사거리점, 아마스빈중계은행사거리점",
            "텐퍼센트커피 도봉구청점, 텐퍼센트도봉구청점",
            "아마스빈 선덕고점, 아마스빈버블티(선덕고점)",
            "부일숯불갈비, 부일갈비",
            "신도림 강촌숯불닭갈비 본점, 강촌닭갈비",
            "이스트우드 도림점, 주식회사 이스트우드카페",
            "콩카페 서울건대점, 콩카페건대점",
            "강강술래 상계지점, 강강술래상계점",
            "짱나라해장국, 짱나라 24시해장국"
    })
    void 이름이_조금_달라도_같은_주소에서_충분히_비슷하면_확인한다(String kakaoName, String licenseName) {
        assertThat(matcher.decide(kakao(kakaoName, "창해로1"), List.of(
                license("same-building-other", BusinessLicenseStatus.OPEN, "국밥집", "창해로1", 0),
                license("it", BusinessLicenseStatus.OPEN, licenseName, "창해로1", 0))))
                .isEqualTo(BusinessVerification.verifiedOpen(SOURCE, "it"));
    }

    @Test
    void 지점명만_겹치는_같은_건물의_다른_가게는_고르지_않는다() {
        assertThat(matcher.decide(kakao("메가MGC커피 청량리롯데캐슬점", "답십리로27"), List.of(
                license("starbucks", BusinessLicenseStatus.OPEN, "스타벅스 청량리역롯데캐슬스카이", "답십리로27", 0))).result())
                .isEqualTo(Result.NO_MATCH);
        assertThat(matcher.decide(kakao("메가MGC커피 청량리롯데캐슬점", "답십리로27"), List.of(
                license("starbucks", BusinessLicenseStatus.OPEN, "스타벅스 청량리역롯데캐슬스카이", "답십리로27", 0),
                license("mega", BusinessLicenseStatus.OPEN, "메가엠지씨커피 청량리롯데캐슬점", "답십리로27", 0))))
                .isEqualTo(BusinessVerification.verifiedOpen(SOURCE, "mega"));
        assertThat(matcher.decide(kakao("신도림참족발 신도림점", "경인로661"), List.of(
                license("other", BusinessLicenseStatus.OPEN, "월화식당 신도림점", "경인로661", 0))).result())
                .isEqualTo(Result.NO_MATCH);
    }

    @Test
    void 같은_브랜드라도_다른_지점은_고르지_않는다() {
        // 건대 스타시티 몰 주소(아차산로272)에 있는 다른 스타벅스
        assertThat(matcher.decide(kakao("스타벅스 건대스타시티점", "아차산로272"), List.of(
                license("other-branch", BusinessLicenseStatus.OPEN, "스타벅스 자양이마트점", "아차산로272", 0))).result())
                .isEqualTo(Result.NO_MATCH);
        assertThat(matcher.decide(kakao("스타벅스 강남점", "창해로1"), List.of(
                license("other-branch", BusinessLicenseStatus.OPEN, "스타벅스 역삼점", "창해로1", 0))).result())
                .isEqualTo(Result.NO_MATCH);
    }

    @Test
    void 비슷한_이름_1등이_폐업이거나_2등과_비슷하면_고르지_않는다() {
        Place place = kakao("부일숯불갈비", "창해로1");

        assertThat(matcher.decide(place, List.of(
                license("closed", BusinessLicenseStatus.CLOSED, "부일숯불갈빗집", "창해로1", 0),
                license("open", BusinessLicenseStatus.OPEN, "부일갈비", "창해로1", 0))).result())
                .isEqualTo(Result.NO_MATCH);
        assertThat(matcher.decide(place, List.of(
                license("a", BusinessLicenseStatus.OPEN, "부일갈비", "창해로1", 0),
                license("b", BusinessLicenseStatus.OPEN, "부일불갈비", "창해로1", 0))).result())
                .isEqualTo(Result.NO_MATCH);
    }

    @Test
    void 비슷한_이름은_같은_도로명_주소이거나_30m_안일_때만_본다() {
        assertThat(matcher.decide(kakao("부일숯불갈비", "창해로1"), List.of(
                license("40m", BusinessLicenseStatus.OPEN, "부일갈비", "다른로9", 4))).result())
                .isEqualTo(Result.NO_MATCH);
        assertThat(matcher.decide(kakao("부일숯불갈비", "창해로1"), List.of(
                license("20m", BusinessLicenseStatus.OPEN, "부일갈비", "다른로9", 2))).result())
                .isEqualTo(Result.VERIFIED_OPEN);
    }

    @Test
    void 강한_일치나_약한_일치가_폐업이면_비슷한_이름의_다른_영업_행으로_확인하지_않는다() {
        assertThat(matcher.decide(kakao("눈꽃돼지", "창해로1"), List.of(
                license("closed", BusinessLicenseStatus.CLOSED, "눈꽃돼지", "창해로1", 0),
                license("similar", BusinessLicenseStatus.OPEN, "눈꽃흑돼지", "창해로1", 0))).result())
                .isEqualTo(Result.CLOSED);
        assertThat(matcher.decide(kakao("포항막회물회", "창해로1"), List.of(
                license("weak-closed", BusinessLicenseStatus.CLOSED, "포항막회", "창해로1", 0),
                license("similar", BusinessLicenseStatus.OPEN, "포항물회", "창해로1", 0))).result())
                .isEqualTo(Result.AMBIGUOUS);
    }

    private static Place kakao(String name, String road) {
        return new Place(BusinessNames.normalize(name), BusinessNames.normalizeKeepingBrackets(name), road, LAT, LNG);
    }

    private static Candidate license(String managementNo, BusinessLicenseStatus status, String businessName,
            String road, int offset) {
        return new Candidate(SOURCE, managementNo, status, BusinessNames.normalize(businessName),
                BusinessNames.normalizeKeepingBrackets(businessName), road, LAT + offset * 0.0001, LNG);
    }

    /** offset: 북쪽으로 offset × 0.0001도(약 11m). */
    private static Candidate row(String managementNo, BusinessLicenseStatus status, String name, String road,
            int offset) {
        return new Candidate(SOURCE, managementNo, status, name, road, LAT + offset * 0.0001, LNG);
    }
}
