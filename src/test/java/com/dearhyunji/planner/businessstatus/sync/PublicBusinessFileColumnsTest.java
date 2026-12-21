package com.dearhyunji.planner.businessstatus.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/** 파일 열 이름·날짜 형식을 API 응답 모양으로 맞추는 규칙. 실제 파일 형식은 2단계에서 확인한다. */
class PublicBusinessFileColumnsTest {

    @Test
    void API_필드명과_예전_LOCALDATA_한글_열_이름을_모두_알아본다() {
        assertThat(PublicBusinessFileImporter.columns(List.of("\uFEFFMNG_NO", "BPLC_NM", "DAT_UPDT_PNT", "CRD_INFO_X")))
                .containsValues("MNG_NO", "BPLC_NM", "DAT_UPDT_PNT", "CRD_INFO_X");

        Map<Integer, String> korean = PublicBusinessFileImporter.columns(List.of("번호", "관리번호", "사업장명",
                "도로명전체주소", "소재지전체주소", "영업상태명", "폐업일자", "좌표정보(x)", "좌표정보(y)", "최종수정시점",
                "데이터갱신일자"));
        assertThat(korean).containsEntry(1, "MNG_NO").containsEntry(2, "BPLC_NM").containsEntry(3, "ROAD_NM_ADDR")
                .containsEntry(4, "LOTNO_ADDR").containsEntry(7, "CRD_INFO_X").containsEntry(8, "CRD_INFO_Y");
        // 갱신 시점은 데이터갱신일자를 최종수정시점보다 먼저 쓴다.
        assertThat(korean).containsEntry(10, "DAT_UPDT_PNT").doesNotContainKey(9);
    }

    @Test
    void 필수_열이_없으면_파일_열_이름과_함께_실패한다() {
        assertThatThrownBy(() -> PublicBusinessFileImporter.columns(List.of("관리번호", "상호")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("BPLC_NM")
                .hasMessageContaining("상호");
    }

    @Test
    void 날짜는_API_형식으로_맞추고_개방자치단체코드가_없으면_관리번호_앞자리로_채운다() {
        assertThat(PublicBusinessFileImporter.apiDate("20190101")).isEqualTo("2019-01-01");
        assertThat(PublicBusinessFileImporter.apiDate("2019.01.01")).isEqualTo("2019-01-01");
        assertThat(PublicBusinessFileImporter.apiDate("")).isEmpty();
        assertThat(PublicBusinessFileImporter.apiDateTime("2019-09-09 23:08:00.0")).isEqualTo("2019-09-09 23:08:00");
        assertThat(PublicBusinessFileImporter.apiDateTime("20190909230800")).isEqualTo("2019-09-09 23:08:00");
        assertThat(PublicBusinessFileImporter.apiDateTime("2019-09-09")).isEqualTo("2019-09-09 00:00:00");
        assertThat(PublicBusinessFileImporter.apiDateTime("2019-09-09 23:08")).isEqualTo("2019-09-09 23:08:00");
        assertThat(PublicBusinessFileImporter.apiDateTime("어제")).isEmpty();

        Map<String, String> item = PublicBusinessFileImporter.item(
                Map.of(0, "MNG_NO", 1, "BPLC_NM", 2, "DAT_UPDT_PNT", 3, "CLSBIZ_YMD"),
                List.of("3000000-101-2020-00001", " 카페 ", "20261210090000", "20250101"));
        assertThat(item).containsEntry("OPN_ATMY_GRP_CD", "3000000").containsEntry("BPLC_NM", "카페")
                .containsEntry("DAT_UPDT_PNT", "2026-12-10 09:00:00").containsEntry("CLSBIZ_YMD", "2025-01-01");
    }
}
