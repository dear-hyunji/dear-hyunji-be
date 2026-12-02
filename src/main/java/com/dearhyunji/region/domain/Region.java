package com.dearhyunji.region.domain;

import java.time.LocalDateTime;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "regions")
public class Region {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 50)
    private String code;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RegionType type;

    @Column(nullable = false, length = 100)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id")
    private Region parent;

    @Column(nullable = false)
    private boolean active;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime updatedAt;

    protected Region() {
    }

    private Region(String code, RegionType type, String name, Region parent, int displayOrder) {
        this.code = requireText(code, "code");
        this.type = Objects.requireNonNull(type, "type");
        this.name = requireText(name, "name");
        this.parent = parent;
        this.active = true;
        if (displayOrder < 0) {
            throw new IllegalArgumentException("displayOrder must not be negative");
        }
        this.displayOrder = displayOrder;
        validateHierarchy();
    }

    public static Region group(String code, String name, int displayOrder) {
        return new Region(code, RegionType.REGION_GROUP, name, null, displayOrder);
    }

    public static Region travelZone(String code, String name, Region parent, int displayOrder) {
        return new Region(code, RegionType.TRAVEL_ZONE, name, Objects.requireNonNull(parent, "parent"), displayOrder);
    }

    public void deactivate() {
        this.active = false;
    }

    @PrePersist
    @PreUpdate
    private void validateHierarchy() {
        if (type == RegionType.REGION_GROUP && parent != null) {
            throw new IllegalStateException("REGION_GROUP cannot have a parent");
        }
        if (type == RegionType.TRAVEL_ZONE
                && (parent == null || parent.getType() != RegionType.REGION_GROUP)) {
            throw new IllegalStateException("TRAVEL_ZONE must have a REGION_GROUP parent");
        }
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value;
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public RegionType getType() {
        return type;
    }

    public String getName() {
        return name;
    }

    public Region getParent() {
        return parent;
    }

    public boolean isActive() {
        return active;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
