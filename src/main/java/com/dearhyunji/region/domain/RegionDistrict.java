package com.dearhyunji.region.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * 여행권역에 들어가는 시·군·구 하나. 마이그레이션으로만 넣고 화면에서 바꾸지 않는다.
 * sido는 짧은 이름(서울·경기·충남…)이고, sigungu가 null이면 그 시·도 전체다.
 */
@Entity
@Table(name = "region_districts")
public class RegionDistrict {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "region_id", nullable = false)
    private Long regionId;

    @Column(nullable = false, length = 10)
    private String sido;

    @Column(length = 20)
    private String sigungu;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    protected RegionDistrict() {
    }

    public Long getRegionId() {
        return regionId;
    }

    public String getSido() {
        return sido;
    }

    public String getSigungu() {
        return sigungu;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    /** 화면에 보일 이름. 시·도 전체면 "부산 전역"처럼 쓴다. */
    public String displayName() {
        return sigungu == null ? sido + " 전역" : sigungu;
    }
}
