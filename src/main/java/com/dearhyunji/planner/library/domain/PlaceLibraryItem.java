package com.dearhyunji.planner.library.domain;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.MapKeyEnumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;

import org.hibernate.annotations.BatchSize;

@Entity
@Table(
        name = "place_library_items",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_place_library_items_planner_kakao",
                columnNames = {"planner_id", "kakao_place_id"}))
public class PlaceLibraryItem {

    public static final int MAX_MEMO_LENGTH = 1000;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "planner_id", nullable = false, updatable = false)
    private Long plannerId;

    @Column(name = "kakao_place_id", nullable = false, updatable = false, length = 50)
    private String kakaoPlaceId;

    @Column(name = "name", nullable = false, length = 200)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 30)
    private PlaceCategory category;

    @Column(name = "kakao_category_name", nullable = false, length = 255)
    private String kakaoCategoryName;

    @Column(name = "phone", length = 30)
    private String phone;

    @Column(name = "address_name", nullable = false, length = 255)
    private String addressName;

    @Column(name = "road_address_name", length = 255)
    private String roadAddressName;

    @Column(name = "longitude", nullable = false, precision = 11, scale = 8)
    private BigDecimal longitude;

    @Column(name = "latitude", nullable = false, precision = 10, scale = 8)
    private BigDecimal latitude;

    @Column(name = "place_url", nullable = false, length = 500)
    private String placeUrl;

    @Column(name = "memo", nullable = false, length = MAX_MEMO_LENGTH)
    private String memo;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private LibraryPlaceStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 30)
    private PlaceVerificationStatus verificationStatus;

    @Column(name = "public_data_source", length = 50)
    private String publicDataSource;

    @Column(name = "public_data_id", length = 100)
    private String publicDataId;

    @Column(name = "public_data_checked_at")
    private LocalDateTime publicDataCheckedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "closed_days_source", nullable = false, length = 30)
    private ClosedDaysSource closedDaysSource;

    @Column(name = "closed_days_checked_at")
    private LocalDateTime closedDaysCheckedAt;

    // 목록에서 장소마다 따로 읽지 않도록 100곳씩 묶어 읽는다(영업 시간도 같음).
    @BatchSize(size = 100)
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "place_library_closed_days",
            joinColumns = @JoinColumn(name = "place_library_item_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "day_of_week", nullable = false, length = 10)
    private Set<ClosedDay> closedDays = new HashSet<>();

    /** 요일별 영업 시간. 들어 있지 않은 요일은 모름이고, 정기 휴무 요일은 넣지 않는다. */
    @BatchSize(size = 100)
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "place_library_opening_hours",
            joinColumns = @JoinColumn(name = "place_library_item_id"))
    @MapKeyEnumerated(EnumType.STRING)
    @MapKeyColumn(name = "day_of_week", length = 10)
    private Map<ClosedDay, OpeningHours> openingHours = new HashMap<>();

    @Column(name = "kakao_refreshed_at", nullable = false)
    private LocalDateTime kakaoRefreshedAt;

    @Column(name = "archived_at")
    private LocalDateTime archivedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected PlaceLibraryItem() {
    }

    public static PlaceLibraryItem register(long plannerId,
            String kakaoPlaceId,
            String name,
            PlaceCategory category,
            String kakaoCategoryName,
            String phone,
            String addressName,
            String roadAddressName,
            BigDecimal longitude,
            BigDecimal latitude,
            String placeUrl,
            String memo,
            Set<ClosedDay> closedDays,
            boolean operatingInfoConfirmed,
            LocalDateTime now) {
        return register(plannerId, kakaoPlaceId, name, category, kakaoCategoryName, phone, addressName,
                roadAddressName, longitude, latitude, placeUrl, memo, closedDays, Map.of(), operatingInfoConfirmed, now);
    }

    public static PlaceLibraryItem register(long plannerId,
            String kakaoPlaceId,
            String name,
            PlaceCategory category,
            String kakaoCategoryName,
            String phone,
            String addressName,
            String roadAddressName,
            BigDecimal longitude,
            BigDecimal latitude,
            String placeUrl,
            String memo,
            Set<ClosedDay> closedDays,
            Map<ClosedDay, OpeningHours> openingHours,
            boolean operatingInfoConfirmed,
            LocalDateTime now) {
        if (plannerId <= 0) {
            throw new IllegalArgumentException("plannerId must be positive");
        }
        requireCoordinates(longitude, latitude);
        LocalDateTime registeredAt = Objects.requireNonNull(now, "now");

        PlaceLibraryItem item = new PlaceLibraryItem();
        item.plannerId = plannerId;
        item.kakaoPlaceId = requireText(kakaoPlaceId, "kakaoPlaceId", 50);
        item.name = requireText(name, "name", 200);
        item.category = Objects.requireNonNull(category, "category");
        item.kakaoCategoryName = requireText(kakaoCategoryName, "kakaoCategoryName", 255);
        item.phone = optionalText(phone, "phone", 30);
        item.addressName = requireText(addressName, "addressName", 255);
        item.roadAddressName = optionalText(roadAddressName, "roadAddressName", 255);
        item.longitude = longitude;
        item.latitude = latitude;
        item.placeUrl = requireText(placeUrl, "placeUrl", 500);
        item.memo = requireMemo(memo);
        item.status = LibraryPlaceStatus.OPEN;
        item.verificationStatus = PlaceVerificationStatus.KAKAO_ONLY;
        item.applyClosedDays(closedDays, operatingInfoConfirmed, registeredAt);
        item.applyOpeningHours(openingHours == null ? Map.of() : openingHours, operatingInfoConfirmed);
        item.kakaoRefreshedAt = registeredAt;
        item.createdAt = registeredAt;
        item.updatedAt = registeredAt;
        return item;
    }

    public void updateMemoAndClosedDays(String memo,
            Set<ClosedDay> closedDays,
            boolean operatingInfoConfirmed,
            LocalDateTime now) {
        updateOperatingInfo(memo, closedDays, null, operatingInfoConfirmed, now);
    }

    /**
     * @param openingHours null이면 지금 영업 시간을 그대로 둔다(영업 시간을 모르는 이전 화면의 수정 요청).
     *                     정기 휴무로 바뀐 요일의 영업 시간은 지운다.
     */
    public void updateOperatingInfo(String memo,
            Set<ClosedDay> closedDays,
            Map<ClosedDay, OpeningHours> openingHours,
            boolean operatingInfoConfirmed,
            LocalDateTime now) {
        this.memo = requireMemo(memo);
        LocalDateTime updated = Objects.requireNonNull(now, "now");
        applyClosedDays(closedDays, operatingInfoConfirmed, updated);
        applyOpeningHours(openingHours == null ? Map.copyOf(this.openingHours) : openingHours,
                operatingInfoConfirmed);
        this.updatedAt = updated;
    }

    public void refreshKakaoSnapshot(String name,
            PlaceCategory category,
            String kakaoCategoryName,
            String phone,
            String addressName,
            String roadAddressName,
            BigDecimal longitude,
            BigDecimal latitude,
            String placeUrl,
            LocalDateTime now) {
        requireCoordinates(longitude, latitude);
        LocalDateTime refreshed = Objects.requireNonNull(now, "now");
        this.name = requireText(name, "name", 200);
        this.category = Objects.requireNonNull(category, "category");
        this.kakaoCategoryName = requireText(kakaoCategoryName, "kakaoCategoryName", 255);
        this.phone = optionalText(phone, "phone", 30);
        this.addressName = requireText(addressName, "addressName", 255);
        this.roadAddressName = optionalText(roadAddressName, "roadAddressName", 255);
        this.longitude = longitude;
        this.latitude = latitude;
        this.placeUrl = requireText(placeUrl, "placeUrl", 500);
        this.kakaoRefreshedAt = refreshed;
        this.updatedAt = refreshed;
    }

    /**
     * 등록·복원 때 공공데이터로 확인한 결과를 남긴다. 영업 중과 매칭되면 PUBLIC_DATA_VERIFIED, 확인했지만 매칭이 없거나
     * 판단할 수 없으면 KAKAO_ONLY다. 조회 실패(checked=false)는 장애만으로 상태를 바꾸지 않도록 아무것도 바꾸지 않는다.
     */
    public void applyPublicDataCheck(boolean checked, String source, String publicDataId, LocalDateTime now) {
        if (!checked) {
            return;
        }
        LocalDateTime checkedAt = Objects.requireNonNull(now, "now");
        boolean verified = source != null && publicDataId != null;
        this.verificationStatus = verified ? PlaceVerificationStatus.PUBLIC_DATA_VERIFIED : PlaceVerificationStatus.KAKAO_ONLY;
        this.publicDataSource = verified ? optionalText(source, "publicDataSource", 50) : null;
        this.publicDataId = verified ? optionalText(publicDataId, "publicDataId", 100) : null;
        this.publicDataCheckedAt = checkedAt;
        this.updatedAt = checkedAt;
    }

    public void archive(LocalDateTime now) {
        LocalDateTime archived = Objects.requireNonNull(now, "now");
        if (archivedAt == null) {
            archivedAt = archived;
            updatedAt = archived;
        }
    }

    public void restore(LocalDateTime now) {
        LocalDateTime restored = Objects.requireNonNull(now, "now");
        if (archivedAt != null) {
            archivedAt = null;
            updatedAt = restored;
        }
    }

    private void applyClosedDays(Set<ClosedDay> days, boolean confirmed, LocalDateTime checkedAt) {
        Set<ClosedDay> normalized = days == null ? Set.of() : Set.copyOf(days);
        if (!confirmed && !normalized.isEmpty()) {
            throw new IllegalArgumentException("unconfirmed operating info cannot have closed days");
        }
        this.closedDays.clear();
        this.closedDays.addAll(normalized);
        this.closedDaysSource = confirmed
                ? ClosedDaysSource.PLANNER_CONFIRMED
                : ClosedDaysSource.UNCONFIRMED;
        this.closedDaysCheckedAt = confirmed ? checkedAt : null;
    }

    /** 운영 정보를 확인하지 않았으면 영업 시간을 두지 않는다. 정기 휴무 요일의 영업 시간은 버린다. */
    private void applyOpeningHours(Map<ClosedDay, OpeningHours> hours, boolean confirmed) {
        Map<ClosedDay, OpeningHours> kept = new EnumMap<>(ClosedDay.class);
        if (confirmed) {
            hours.forEach((day, value) -> {
                if (!closedDays.contains(Objects.requireNonNull(day, "day"))) {
                    kept.put(day, Objects.requireNonNull(value, "openingHours"));
                }
            });
        }
        this.openingHours.keySet().retainAll(kept.keySet());
        this.openingHours.putAll(kept);
    }

    private static String requireMemo(String memo) {
        if (memo == null || memo.length() > MAX_MEMO_LENGTH) {
            throw new IllegalArgumentException("memo must be present and at most " + MAX_MEMO_LENGTH + " characters");
        }
        return memo;
    }

    private static String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank() || value.length() > maxLength) {
            throw new IllegalArgumentException(field + " must be present and at most " + maxLength + " characters");
        }
        return value;
    }

    private static String optionalText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        if (value.length() > maxLength) {
            throw new IllegalArgumentException(field + " must be at most " + maxLength + " characters");
        }
        return value;
    }

    private static void requireCoordinates(BigDecimal longitude, BigDecimal latitude) {
        Objects.requireNonNull(longitude, "longitude");
        Objects.requireNonNull(latitude, "latitude");
        if (longitude.compareTo(BigDecimal.valueOf(-180)) < 0
                || longitude.compareTo(BigDecimal.valueOf(180)) > 0
                || latitude.compareTo(BigDecimal.valueOf(-90)) < 0
                || latitude.compareTo(BigDecimal.valueOf(90)) > 0) {
            throw new IllegalArgumentException("coordinates are out of range");
        }
    }

    public Long getId() {
        return id;
    }

    public Long getPlannerId() {
        return plannerId;
    }

    public String getKakaoPlaceId() {
        return kakaoPlaceId;
    }

    public String getName() {
        return name;
    }

    public PlaceCategory getCategory() {
        return category;
    }

    public String getKakaoCategoryName() {
        return kakaoCategoryName;
    }

    public String getPhone() {
        return phone;
    }

    public String getAddressName() {
        return addressName;
    }

    public String getRoadAddressName() {
        return roadAddressName;
    }

    public BigDecimal getLongitude() {
        return longitude;
    }

    public BigDecimal getLatitude() {
        return latitude;
    }

    public String getPlaceUrl() {
        return placeUrl;
    }

    public String getMemo() {
        return memo;
    }

    public LibraryPlaceStatus getStatus() {
        return status;
    }

    public PlaceVerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public String getPublicDataSource() {
        return publicDataSource;
    }

    public String getPublicDataId() {
        return publicDataId;
    }

    public LocalDateTime getPublicDataCheckedAt() {
        return publicDataCheckedAt;
    }

    public ClosedDaysSource getClosedDaysSource() {
        return closedDaysSource;
    }

    public LocalDateTime getClosedDaysCheckedAt() {
        return closedDaysCheckedAt;
    }

    public Set<ClosedDay> getClosedDays() {
        return Set.copyOf(closedDays);
    }

    /** 월~일 순서의 읽기 전용 사본. */
    public Map<ClosedDay, OpeningHours> getOpeningHours() {
        return openingHours.isEmpty() ? Map.of() : java.util.Collections.unmodifiableMap(new EnumMap<>(openingHours));
    }

    public LocalDateTime getKakaoRefreshedAt() {
        return kakaoRefreshedAt;
    }

    public LocalDateTime getArchivedAt() {
        return archivedAt;
    }

    public boolean isArchived() {
        return archivedAt != null;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public long getVersion() {
        return version;
    }
}
