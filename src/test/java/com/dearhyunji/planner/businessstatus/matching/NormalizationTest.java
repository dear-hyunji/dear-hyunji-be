package com.dearhyunji.planner.businessstatus.matching;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class NormalizationTest {

    @Test
    void 상호는_법인_표기_괄호_공백_특수문자를_빼고_영문을_소문자로() {
        assertThat(BusinessNames.normalize("(주)스타벅스 강릉점 [2층]")).isEqualTo("스타벅스강릉점");
        assertThat(BusinessNames.normalize("주식회사 Cafe-Mellow & Co.")).isEqualTo("cafemellowco");
        assertThat(BusinessNames.normalize("1988평화숯불구이 청주강서점")).isEqualTo("1988평화숯불구이청주강서점");
        assertThat(BusinessNames.normalize(null)).isEmpty();
        assertThat(BusinessNames.normalize("주)비사벌")).isEqualTo("비사벌");
        assertThat(BusinessNames.normalize("(유)한성식품 옥이네")).isEqualTo("한성식품옥이네");
    }

    @Test
    void 괄호를_남긴_정규화는_괄호_안_지점명과_한글_상호를_지우지_않는다() {
        assertThat(BusinessNames.normalizeKeepingBrackets("아마스빈버블티(선덕고점)")).isEqualTo("아마스빈버블티선덕고점");
        assertThat(BusinessNames.normalizeKeepingBrackets("(주)REK(렉)")).isEqualTo("rek렉");
    }

    @Test
    void 이름_유사도는_겹치는_두_글자_조각_비율이고_첫_두_글자가_어느_쪽에도_없으면_0() {
        assertThat(BusinessNames.similarity("메가mgc커피상왕십리역점", "메가엠지씨커피상왕십리역점")).isGreaterThanOrEqualTo(0.6);
        assertThat(BusinessNames.similarity("스타벅스강남점", "스타벅스역삼점")).isEqualTo(0.5);
        // 지점명만 겹침
        assertThat(BusinessNames.similarity("메가mgc커피청량리롯데캐슬점", "스타벅스청량리역롯데캐슬스카이")).isZero();
        assertThat(BusinessNames.similarity("카페", "카페a")).isZero();
    }

    @Test
    void 약한_일치는_2자_이상인_쪽이_다른_쪽에_들어_있을_때() {
        assertThat(BusinessNames.oneContainsOther("카페a", "카페a본점")).isTrue();
        assertThat(BusinessNames.oneContainsOther("a", "카페a")).isFalse();
        assertThat(BusinessNames.oneContainsOther("", "카페a")).isFalse();
    }

    @Test
    void 도로명_주소는_도로명과_건물번호만_남겨_공공데이터와_카카오_표기를_맞춘다() {
        // 공공데이터 실제 응답 표기
        assertThat(RoadAddresses.normalize("충청북도 청주시 흥덕구 강서로 118, 2층 205호 (강서동)")).isEqualTo("강서로118");
        assertThat(RoadAddresses.normalize("서울특별시 중구 남대문시장2가길 6-4, 1층 (남창동)")).isEqualTo("남대문시장2가길6-4");
        assertThat(RoadAddresses.normalize("서울특별시 중구 다산로44길 99 (신당동)")).isEqualTo("다산로44길99");
        // 카카오 road_address_name 표기
        assertThat(RoadAddresses.normalize("서울 중구 소공로 63")).isEqualTo("소공로63");
        assertThat(RoadAddresses.normalize("서울특별시 중구 소공로 63, 신세계백화점건물 지하1층 (충무로1가)"))
                .isEqualTo("소공로63");
        assertThat(RoadAddresses.normalize("서울 중구 세종대로 지하 2")).isEqualTo("세종대로지하2");
        assertThat(RoadAddresses.normalize("강원특별자치도 강릉시 창해로 1")).isEqualTo("창해로1");
    }

    @Test
    void 도로명을_찾지_못하면_null() {
        assertThat(RoadAddresses.normalize("")).isNull();
        assertThat(RoadAddresses.normalize(null)).isNull();
        assertThat(RoadAddresses.normalize("강원특별자치도 강릉시 주문진읍")).isNull();
    }
}
