package com.dearhyunji.guest.myplan.domain;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

@Entity
@Table(name = "my_plans")
public class MyPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "guest_profile_id", nullable = false, updatable = false)
    private Long guestProfileId;

    @Column(name = "trip_request_id", nullable = false, updatable = false)
    private Long tripRequestId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @ElementCollection
    @CollectionTable(name = "my_plan_items", joinColumns = @JoinColumn(name = "my_plan_id"))
    private List<MyPlanItem> items = new ArrayList<>();

    protected MyPlan() {
    }

    public static MyPlan start(long guestProfileId, long tripRequestId, LocalDateTime now) {
        MyPlan plan = new MyPlan();
        plan.guestProfileId = guestProfileId;
        plan.tripRequestId = tripRequestId;
        plan.createdAt = now;
        plan.updatedAt = now;
        return plan;
    }

    public void replace(List<MyPlanItem> items, LocalDateTime now) {
        this.items.clear();
        this.items.addAll(items);
        this.updatedAt = now;
    }

    public Long getId() {
        return id;
    }

    public Long getGuestProfileId() {
        return guestProfileId;
    }

    public Long getTripRequestId() {
        return tripRequestId;
    }

    public List<MyPlanItem> getItems() {
        return items.stream()
                .sorted(Comparator.comparingInt(MyPlanItem::getDayNo).thenComparingInt(MyPlanItem::getSortOrder))
                .toList();
    }
}
