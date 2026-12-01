package com.dearhyunji.region.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class RegionTest {

    @Test
    void createsRegionGroupWithoutParent() {
        Region group = Region.group("SEOUL", "서울", 1);

        assertThat(group.getType()).isEqualTo(RegionType.REGION_GROUP);
        assertThat(group.getParent()).isNull();
        assertThat(group.isActive()).isTrue();
    }

    @Test
    void createsTravelZoneOnlyWithRegionGroupParent() {
        Region group = Region.group("SEOUL", "서울", 1);
        Region travelZone = Region.travelZone("SEOUL_SE", "동남권", group, 1);

        assertThat(travelZone.getType()).isEqualTo(RegionType.TRAVEL_ZONE);
        assertThat(travelZone.getParent()).isSameAs(group);
    }

    @Test
    void rejectsTravelZoneParentAsAnotherTravelZone() {
        Region group = Region.group("SEOUL", "서울", 1);
        Region travelZone = Region.travelZone("SEOUL_SE", "동남권", group, 1);

        assertThatThrownBy(() -> Region.travelZone("INVALID", "잘못된 지역", travelZone, 1))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("REGION_GROUP parent");
    }

    @Test
    void deactivationDoesNotRemoveRegionIdentity() {
        Region region = Region.group("SEOUL", "서울", 1);

        region.deactivate();

        assertThat(region.isActive()).isFalse();
        assertThat(region.getCode()).isEqualTo("SEOUL");
    }
}
