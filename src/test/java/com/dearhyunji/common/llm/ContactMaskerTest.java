package com.dearhyunji.common.llm;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ContactMaskerTest {

    @Test
    void 전화번호와_이메일을_가린다() {
        assertThat(ContactMasker.mask("사장님 010-1234-5678, 매장 033 123 4567, +82 10 9876 5432"))
                .isEqualTo("사장님 [연락처], 매장 [연락처], [연락처]");
        assertThat(ContactMasker.mask("예약은 owner.kim+trip@example.co.kr 로"))
                .isEqualTo("예약은 [연락처] 로");
    }

    @Test
    void 가격_영업시간_날짜_같은_숫자는_그대로_둔다() {
        assertThat(ContactMasker.mask("2층 창가, 1인 15000원, 10:00-21:00, 2027-01-04"))
                .isEqualTo("2층 창가, 1인 15000원, 10:00-21:00, 2027-01-04");
    }

    @Test
    void null과_빈_값은_빈_문자열() {
        assertThat(ContactMasker.mask(null)).isEmpty();
        assertThat(ContactMasker.mask("")).isEmpty();
    }
}
