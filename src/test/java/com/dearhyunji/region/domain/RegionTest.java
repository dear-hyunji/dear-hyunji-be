package com.dearhyunji.region.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class RegionTest {

    @Test
    void createsSidoWithoutParent() {
        Region sido = Region.sido("1100000000", "서울특별시", 1);

        assertThat(sido.getType()).isEqualTo(RegionType.SIDO);
        assertThat(sido.getParent()).isNull();
        assertThat(sido.isActive()).isTrue();
    }

    @Test
    void createsSigunguOnlyWithSidoParent() {
        Region sido = Region.sido("1100000000", "서울특별시", 1);
        Region sigungu = Region.sigungu("1168000000", "강남구", sido, 1);

        assertThat(sigungu.getType()).isEqualTo(RegionType.SIGUNGU);
        assertThat(sigungu.getParent()).isSameAs(sido);
    }

    @Test
    void rejectsSigunguParentAsAnotherSigungu() {
        Region sido = Region.sido("1100000000", "서울특별시", 1);
        Region sigungu = Region.sigungu("1168000000", "강남구", sido, 1);

        assertThatThrownBy(() -> Region.sigungu("1168010000", "잘못된 지역", sigungu, 1))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SIDO parent");
    }

    @Test
    void deactivationDoesNotRemoveRegionIdentity() {
        Region region = Region.sido("1100000000", "서울특별시", 1);

        region.deactivate();

        assertThat(region.isActive()).isFalse();
        assertThat(region.getCode()).isEqualTo("1100000000");
    }
}
