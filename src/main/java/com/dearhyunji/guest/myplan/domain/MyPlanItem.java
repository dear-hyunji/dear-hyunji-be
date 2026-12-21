package com.dearhyunji.guest.myplan.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public class MyPlanItem {

    @Column(name = "day_no", nullable = false)
    private int dayNo;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(name = "proposal_slot_id", nullable = false)
    private long slotId;

    protected MyPlanItem() {
    }

    public MyPlanItem(int dayNo, int sortOrder, long slotId) {
        this.dayNo = dayNo;
        this.sortOrder = sortOrder;
        this.slotId = slotId;
    }

    public int getDayNo() {
        return dayNo;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public long getSlotId() {
        return slotId;
    }
}
