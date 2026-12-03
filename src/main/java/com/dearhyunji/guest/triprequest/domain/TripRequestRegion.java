package com.dearhyunji.guest.triprequest.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

// 의뢰서의 권역별 일정 한 줄. 자기 id가 있는 이유: 제안서가 이 행을 가리킨다
// (UNIQUE (trip_request_region_id, planner_id), Proposal Owner 홍정현).
@Entity
@Table(name = "trip_request_regions")
public class TripRequestRegion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_request_id", nullable = false, updatable = false)
    private TripRequest tripRequest;

    @Column(name = "region_id", nullable = false, updatable = false)
    private Long regionId;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    // 1부터. 날짜순으로 서버가 매긴다.
    @Column(name = "visit_order", nullable = false)
    private int visitOrder;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected TripRequestRegion() {
    }

    TripRequestRegion(TripRequest tripRequest, TripLeg leg, int visitOrder, LocalDateTime now) {
        this.tripRequest = tripRequest;
        this.regionId = leg.regionId();
        this.startDate = leg.startDate();
        this.endDate = leg.endDate();
        this.visitOrder = visitOrder;
        this.createdAt = now;
    }

    public Long getId() {
        return id;
    }

    public Long getRegionId() {
        return regionId;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public int getVisitOrder() {
        return visitOrder;
    }
}
