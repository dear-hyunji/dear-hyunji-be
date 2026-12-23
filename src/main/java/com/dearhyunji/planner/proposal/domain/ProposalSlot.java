package com.dearhyunji.planner.proposal.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.ClosedDaysSource;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.library.domain.PlaceVerificationStatus;

/**
 * 제출된 제안서의 칸. 제출 당시 장소 snapshot이라 장소함을 고치거나 보관 해제해도 바뀌지 않는다.
 * 다시 제출하면 제안서의 칸 행을 통째로 바꾸며, 열람(LOCKED) 이후에는 바뀌지 않는다.
 */
@Entity
@Table(name = "proposal_slots")
public class ProposalSlot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "proposal_id", nullable = false, updatable = false)
    private Long proposalId;

    @Column(name = "day_no", nullable = false, updatable = false)
    private int dayNo;

    @Column(name = "visit_date", nullable = false, updatable = false)
    private LocalDate visitDate;

    @Column(name = "sort_order", nullable = false, updatable = false)
    private int sortOrder;

    @Enumerated(EnumType.STRING)
    @Column(name = "source", nullable = false, length = 20, updatable = false)
    private SlotSource source;

    @Column(name = "library_place_id", updatable = false)
    private Long libraryPlaceId;

    @Column(name = "kakao_place_id", nullable = false, length = 50, updatable = false)
    private String kakaoPlaceId;

    @Column(name = "name", nullable = false, length = 200, updatable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", nullable = false, length = 30, updatable = false)
    private PlaceCategory category;

    @Column(name = "phone", length = 30, updatable = false)
    private String phone;

    @Column(name = "address_name", nullable = false, length = 255, updatable = false)
    private String addressName;

    @Column(name = "road_address_name", length = 255, updatable = false)
    private String roadAddressName;

    @Column(name = "longitude", nullable = false, precision = 11, scale = 8, updatable = false)
    private BigDecimal longitude;

    @Column(name = "latitude", nullable = false, precision = 10, scale = 8, updatable = false)
    private BigDecimal latitude;

    @Column(name = "place_url", nullable = false, length = 500, updatable = false)
    private String placeUrl;

    /** 월요일 1, 화요일 2, … 일요일 64를 더한 7비트 값. */
    @Column(name = "closed_days_mask", nullable = false, updatable = false)
    private int closedDaysMask;

    @Enumerated(EnumType.STRING)
    @Column(name = "closed_days_source", nullable = false, length = 30, updatable = false)
    private ClosedDaysSource closedDaysSource;

    @Column(name = "closed_days_checked_at", updatable = false)
    private LocalDateTime closedDaysCheckedAt;

    @Column(name = "visit_time", nullable = false, length = 5, updatable = false)
    private String visitTime;

    @Column(name = "meal", length = 10, updatable = false)
    private String meal;

    /** 게스트에게 보이는 추천 문구. 장소함의 플래너 내부 메모와 다르다. */
    @Column(name = "note", nullable = false, length = 500, updatable = false)
    private String note;

    @Column(name = "blind", nullable = false, updatable = false)
    private boolean blind;

    @Column(name = "owner_recommended", nullable = false, updatable = false)
    private boolean ownerRecommended;

    @Column(name = "price", nullable = false, updatable = false)
    private int price;

    @Column(name = "hint", nullable = false, length = 100, updatable = false)
    private String hint;

    @Column(name = "response", nullable = false, length = 500, updatable = false)
    private String response;

    @Enumerated(EnumType.STRING)
    @Column(name = "badge_kind", nullable = false, length = 20, updatable = false)
    private BadgeKind badgeKind;

    @Enumerated(EnumType.STRING)
    @Column(name = "badge_source", nullable = false, length = 20, updatable = false)
    private BadgeSource badgeSource;

    /** 새 제출의 단순 AI 미검증 안내를 과거에 제출 허용했던 미해결 CHECK와 구분한다. */
    @Column(name = "ai_unchecked", nullable = false, updatable = false)
    private boolean aiUnchecked;

    /** 제출 때 장소함의 공공데이터(인허가) 확인 상태. 장소함에 없는 칸은 KAKAO_ONLY. */
    @Enumerated(EnumType.STRING)
    @Column(name = "verification", nullable = false, length = 30, updatable = false)
    private PlaceVerificationStatus verification;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected ProposalSlot() {
    }

    /**
     * @param badgeKind·badgeSource 제출 직전 검증에서 이 칸이 받은 결과
     * @param verification         제출 때 장소함의 공공데이터 확인 상태
     */
    public static ProposalSlot of(long proposalId, DraftContent.Day day, int sortOrder, DraftContent.Item item,
            BadgeKind badgeKind, BadgeSource badgeSource, boolean aiUnchecked,
            PlaceVerificationStatus verification, LocalDateTime now) {
        ProposalSlot slot = new ProposalSlot();
        slot.proposalId = proposalId;
        slot.dayNo = day.day();
        slot.visitDate = day.date();
        slot.sortOrder = sortOrder;
        slot.source = item.source();
        slot.libraryPlaceId = item.libraryPlaceId();
        DraftContent.Place place = item.place();
        slot.kakaoPlaceId = place.kakaoPlaceId();
        slot.name = place.name();
        slot.category = place.category();
        slot.phone = place.phone();
        slot.addressName = place.addressName();
        slot.roadAddressName = place.roadAddressName();
        slot.longitude = place.longitude();
        slot.latitude = place.latitude();
        slot.placeUrl = place.placeUrl();
        slot.closedDaysMask = toMask(item.closedDays());
        slot.closedDaysSource = item.operatingInfoConfirmed()
                ? ClosedDaysSource.PLANNER_CONFIRMED
                : ClosedDaysSource.UNCONFIRMED;
        slot.closedDaysCheckedAt = item.closedDaysCheckedAt();
        slot.visitTime = item.time();
        slot.meal = item.meal();
        slot.note = item.memo();
        slot.blind = item.blind();
        slot.ownerRecommended = item.ownerRecommended();
        slot.price = item.price();
        slot.hint = item.hint();
        slot.response = item.response();
        slot.badgeKind = badgeKind;
        slot.badgeSource = badgeSource;
        slot.aiUnchecked = aiUnchecked;
        slot.verification = verification;
        slot.createdAt = now;
        return slot;
    }

    static int toMask(Set<ClosedDay> days) {
        int mask = 0;
        for (ClosedDay day : days) {
            mask |= 1 << day.ordinal();
        }
        return mask;
    }

    static Set<ClosedDay> fromMask(int mask) {
        Set<ClosedDay> days = EnumSet.noneOf(ClosedDay.class);
        for (ClosedDay day : ClosedDay.values()) {
            if ((mask & (1 << day.ordinal())) != 0) {
                days.add(day);
            }
        }
        return days;
    }

    public Long getId() {
        return id;
    }

    public Long getProposalId() {
        return proposalId;
    }

    public int getDayNo() {
        return dayNo;
    }

    public LocalDate getVisitDate() {
        return visitDate;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public SlotSource getSource() {
        return source;
    }

    public Long getLibraryPlaceId() {
        return libraryPlaceId;
    }

    public String getName() {
        return name;
    }

    public PlaceCategory getCategory() {
        return category;
    }

    public Set<ClosedDay> getClosedDays() {
        return fromMask(closedDaysMask);
    }

    public String getKakaoPlaceId() {
        return kakaoPlaceId;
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

    public String getNote() {
        return note;
    }

    public boolean isBlind() {
        return blind;
    }

    public int getPrice() {
        return price;
    }

    public String getVisitTime() {
        return visitTime;
    }

    public String getMeal() {
        return meal;
    }

    public boolean isOwnerRecommended() {
        return ownerRecommended;
    }

    public String getHint() {
        return hint;
    }

    public String getResponse() {
        return response;
    }

    public boolean isOperatingInfoConfirmed() {
        return closedDaysSource == ClosedDaysSource.PLANNER_CONFIRMED;
    }

    public LocalDateTime getClosedDaysCheckedAt() {
        return closedDaysCheckedAt;
    }

    public BadgeKind getBadgeKind() {
        return badgeKind;
    }

    public BadgeSource getBadgeSource() {
        return badgeSource;
    }

    public boolean isAiUnchecked() {
        return aiUnchecked;
    }

    public PlaceVerificationStatus getVerification() {
        return verification;
    }
}
