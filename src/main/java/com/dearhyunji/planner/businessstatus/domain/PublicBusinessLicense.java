package com.dearhyunji.planner.businessstatus.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.dearhyunji.planner.businessstatus.matching.BusinessNames;
import com.dearhyunji.planner.businessstatus.matching.RoadAddresses;

/** 로컬에 적재한 인허가 사업장 한 행. (source, managementNo)로 upsert한다. BusinessStatus 모듈 밖에서는 쓰지 않는다. */
@Entity
@Table(name = "public_business_licenses")
public class PublicBusinessLicense {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "source", nullable = false, length = 50)
    private String source;

    @Column(name = "management_no", nullable = false, length = 100)
    private String managementNo;

    @Column(name = "local_government_code", nullable = false, length = 10)
    private String localGovernmentCode;

    @Column(name = "business_name", nullable = false, length = 200)
    private String businessName;

    @Column(name = "normalized_name", nullable = false, length = 200)
    private String normalizedName;

    @Column(name = "road_address", length = 300)
    private String roadAddress;

    @Column(name = "normalized_road_address", length = 200)
    private String normalizedRoadAddress;

    @Column(name = "jibun_address", length = 300)
    private String jibunAddress;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private BusinessLicenseStatus status;

    @Column(name = "status_code", nullable = false, length = 10)
    private String statusCode;

    @Column(name = "closed_date")
    private LocalDate closedDate;

    @Column(name = "latitude", precision = 10, scale = 8)
    private BigDecimal latitude;

    @Column(name = "longitude", precision = 11, scale = 8)
    private BigDecimal longitude;

    @Column(name = "source_updated_at", nullable = false)
    private LocalDateTime sourceUpdatedAt;

    @Column(name = "synced_at", nullable = false)
    private LocalDateTime syncedAt;

    protected PublicBusinessLicense() {
    }

    public static PublicBusinessLicense create(String source, PublicBusinessRecord record, LocalDateTime now) {
        PublicBusinessLicense license = new PublicBusinessLicense();
        license.source = Objects.requireNonNull(source, "source");
        license.managementNo = Objects.requireNonNull(record.managementNo(), "managementNo");
        license.apply(record, now);
        return license;
    }

    /** 같은 사업장의 새 원천 값으로 덮어쓴다. 일간 동기화가 3일을 겹쳐 읽으므로 같은 값이 여러 번 와도 된다. */
    public void apply(PublicBusinessRecord record, LocalDateTime now) {
        this.localGovernmentCode = record.localGovernmentCode();
        this.businessName = record.businessName();
        this.normalizedName = BusinessNames.normalize(record.businessName());
        this.roadAddress = record.roadAddress();
        this.normalizedRoadAddress = RoadAddresses.normalize(record.roadAddress());
        this.jibunAddress = record.jibunAddress();
        this.status = record.status();
        this.statusCode = record.statusCode();
        this.closedDate = record.closedDate();
        this.latitude = record.latitude();
        this.longitude = record.longitude();
        this.sourceUpdatedAt = record.sourceUpdatedAt();
        this.syncedAt = Objects.requireNonNull(now, "now");
    }

    public Long getId() {
        return id;
    }

    public String getSource() {
        return source;
    }

    public String getManagementNo() {
        return managementNo;
    }

    public String getBusinessName() {
        return businessName;
    }

    public String getNormalizedName() {
        return normalizedName;
    }

    public String getNormalizedRoadAddress() {
        return normalizedRoadAddress;
    }

    public BusinessLicenseStatus getStatus() {
        return status;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }
}
