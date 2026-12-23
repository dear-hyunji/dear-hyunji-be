package com.dearhyunji.guest.triprequest.domain;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import jakarta.persistence.CascadeType;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.ListIndexBase;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;

// 유빈이 의뢰서. 권역 일정·목적·안 탈 이동수단까지 이 Aggregate 하나로 저장·수정한다.
// 입력 규칙은 전부 open()에 모아 둔다 → 나중에 수정 API(F-REQ-06)도 같은 규칙을 탄다.
@Entity
@Table(name = "trip_requests")
public class TripRequest {

    public static final int MAX_REGIONS = 3;
    public static final int MAX_NOTES_LENGTH = 1000;
    // 의뢰서 전체 기간(첫 권역 시작 ~ 마지막 권역 끝) 상한. 6박 7일. 늘릴 땐 이 값과 docs/errors.md만 바꾼다.
    public static final int MAX_TRIP_DAYS = 7;
    // 인당 경비 상한(원). 프론트 입력 칸도 같은 값으로 막는다.
    public static final int MAX_BUDGET_PER_PERSON_WON = 10_000_000;
    public static final int MAX_CLARIFICATIONS = 3;
    // 여행 중에도 남은 일정을 계속 제안받을 수 있게 마감은 여행 마지막 날 끝으로(2026-12-03 합의).
    public static final LocalTime AUTO_CLOSE_TIME = LocalTime.of(23, 59);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // 소유자 조건 조회(IDOR 방지)에 쓰는 키.
    @Column(name = "guest_profile_id", nullable = false, updatable = false)
    private Long guestProfileId;

    // '이 의뢰서로 새로 쓰기'(F-REQ-06)로 만든 경우만 값이 있다.
    @Column(name = "source_trip_request_id", updatable = false)
    private Long sourceTripRequestId;

    // 요청 전체 기간 = 가장 빠른 권역 시작일 ~ 가장 늦은 권역 종료일(D8). 목록·피드 정렬용 사본.
    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "women", nullable = false)
    private int women;

    @Column(name = "men", nullable = false)
    private int men;

    @Column(name = "budget_per_person_won", nullable = false)
    private int budgetPerPersonWon;

    @Column(name = "notes", nullable = false, length = MAX_NOTES_LENGTH)
    private String notes;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private TripRequestStatus status;

    // 마지막 권역 종료일 23:59(Asia/Seoul). 자동 마감 배치가 (status, auto_close_at) 인덱스로 찾는다.
    @Column(name = "auto_close_at", nullable = false)
    private LocalDateTime autoCloseAt;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    // 인기순 정렬용. 엔티티로 +1 하지 않고 UPDATE 한 줄로 올린다(동시 조회에도 안 잃어버리게).
    @Column(name = "view_count", nullable = false, insertable = false, updatable = false)
    private long viewCount;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    // 목적은 순서가 곧 순위. priority 1이 가장 중요한 목적이다.
    // 목록에서 의뢰서 여러 개를 읽을 때 컬렉션을 IN 한 번으로 모아 읽는다(1+N 방지).
    @BatchSize(size = 100)
    @ElementCollection
    @CollectionTable(name = "trip_request_purposes", joinColumns = @JoinColumn(name = "trip_request_id"))
    @OrderColumn(name = "priority")
    @ListIndexBase(1)
    @Enumerated(EnumType.STRING)
    @Column(name = "purpose", nullable = false, length = 30)
    private List<TripPurpose> purposes = new ArrayList<>();

    // 안 탈 수단은 순서가 없다. 같은 값이 두 번 와도 한 번만 저장.
    @BatchSize(size = 100)
    @ElementCollection
    @CollectionTable(name = "trip_request_excluded_transports", joinColumns = @JoinColumn(name = "trip_request_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "transport", nullable = false, length = 30)
    private Set<Transport> excludedTransports = new HashSet<>();

    @BatchSize(size = 100)
    @ElementCollection
    @CollectionTable(name = "trip_request_clarifications", joinColumns = @JoinColumn(name = "trip_request_id"))
    @OrderColumn(name = "sort_order")
    @ListIndexBase(1)
    private List<TripClarification> clarifications = new ArrayList<>();

    @BatchSize(size = 100)
    @OneToMany(mappedBy = "tripRequest", cascade = {CascadeType.PERSIST, CascadeType.REMOVE}, orphanRemoval = true)
    @OrderBy("visitOrder ASC")
    private List<TripRequestRegion> regions = new ArrayList<>();

    protected TripRequest() {
    }

    public static TripRequest open(long guestProfileId, List<TripLeg> legs, Integer women, Integer men,
            Integer budgetPerPersonWon, List<TripPurpose> purposes, Set<Transport> excludedTransports,
            String notes, List<TripClarification> clarifications, LocalDateTime now) {
        List<TripLeg> ordered = orderedLegs(legs);
        requirePeople(women, men);
        requirePurposes(purposes);
        requireBudget(budgetPerPersonWon);
        requireTransport(excludedTransports);
        String cleanNotes = cleanNotes(notes);
        List<TripClarification> cleanClarifications = cleanClarifications(clarifications, cleanNotes);

        LocalDate firstStart = ordered.getFirst().startDate();
        LocalDate lastEnd = ordered.stream().map(TripLeg::endDate).max(Comparator.naturalOrder()).orElseThrow();
        // 지난 날짜는 의뢰 불가. 오늘 출발은 허용: 여행 중에 남은 일정을 새로 의뢰할 수 있어야 해서.
        if (firstStart.isBefore(now.toLocalDate())) {
            throw new ApiException(TripRequestErrorCode.PAST_DATE);
        }
        if (ChronoUnit.DAYS.between(firstStart, lastEnd) + 1 > MAX_TRIP_DAYS) {
            throw new ApiException(TripRequestErrorCode.TRIP_TOO_LONG);
        }

        TripRequest request = new TripRequest();
        request.guestProfileId = guestProfileId;
        request.startDate = firstStart;
        request.endDate = lastEnd;
        request.women = women;
        request.men = men;
        request.budgetPerPersonWon = budgetPerPersonWon;
        request.notes = cleanNotes;
        request.status = TripRequestStatus.OPEN;
        request.autoCloseAt = lastEnd.atTime(AUTO_CLOSE_TIME);
        request.createdAt = now;
        request.updatedAt = now;
        request.purposes.addAll(purposes);
        request.excludedTransports.addAll(excludedTransports);
        request.clarifications.addAll(cleanClarifications);
        for (int i = 0; i < ordered.size(); i++) {
            request.regions.add(new TripRequestRegion(request, ordered.get(i), i + 1, now));
        }
        return request;
    }

    public void linkSource(TripRequest source) {
        if (id != null) {
            throw new IllegalStateException("source can only be set before save");
        }
        this.sourceTripRequestId = source.getId();
    }

    public boolean isEditableAt(LocalDateTime now) {
        return status == TripRequestStatus.OPEN && now.isBefore(autoCloseAt);
    }

    public boolean hasSameLegsAs(TripRequest draft) {
        if (regions.size() != draft.regions.size()) {
            return false;
        }
        for (int i = 0; i < regions.size(); i++) {
            TripRequestRegion mine = regions.get(i);
            TripRequestRegion other = draft.regions.get(i);
            if (!mine.getRegionId().equals(other.getRegionId())
                    || !mine.getStartDate().equals(other.getStartDate())
                    || !mine.getEndDate().equals(other.getEndDate())) {
                return false;
            }
        }
        return true;
    }

    public void clearLegs() {
        regions.clear();
    }

    public void clearContents() {
        purposes.clear();
        excludedTransports.clear();
        clarifications.clear();
    }

    public void reviseFrom(TripRequest draft, LocalDateTime now) {
        this.startDate = draft.startDate;
        this.endDate = draft.endDate;
        this.women = draft.women;
        this.men = draft.men;
        this.budgetPerPersonWon = draft.budgetPerPersonWon;
        this.notes = draft.notes;
        this.autoCloseAt = draft.autoCloseAt;
        this.updatedAt = now;
        this.purposes.addAll(draft.purposes);
        this.excludedTransports.addAll(draft.excludedTransports);
        this.clarifications.addAll(draft.clarifications);
    }

    public void copyLegsFrom(TripRequest draft, LocalDateTime now) {
        for (TripRequestRegion row : draft.regions) {
            TripLeg leg = new TripLeg(row.getRegionId(), row.getStartDate(), row.getEndDate());
            this.regions.add(new TripRequestRegion(this, leg, row.getVisitOrder(), now));
        }
    }

    // 방문 순서는 사용자가 고른 순서가 아니라 날짜순.
    // 기간이 안 겹치니 날짜순이 곧 실제 이동 순서이고, 프론트 입력 순서에 따라 결과가 달라지지 않는다.
    private static List<TripLeg> orderedLegs(List<TripLeg> legs) {
        if (legs == null || legs.isEmpty()) {
            throw new ApiException(TripRequestErrorCode.REGION_REQUIRED);
        }
        if (legs.size() > MAX_REGIONS) {
            throw new ApiException(TripRequestErrorCode.TOO_MANY_REGIONS);
        }
        // 같은 권역 두 번은 MVP에서 불허(D7). DB UNIQUE 전에 400으로 먼저 막는다.
        if (legs.stream().map(TripLeg::regionId).distinct().count() != legs.size()) {
            throw new ApiException(TripRequestErrorCode.DUPLICATE_REGION);
        }
        List<TripLeg> ordered = legs.stream()
                .sorted(Comparator.comparing(TripLeg::startDate).thenComparing(TripLeg::endDate))
                .toList();
        // 사이 빈 날은 허용, 겹침만 막는다(D8). 행끼리 비교라 DB CHECK로는 못 막음.
        for (int i = 1; i < ordered.size(); i++) {
            if (ordered.get(i).overlaps(ordered.get(i - 1))) {
                throw new ApiException(TripRequestErrorCode.OVERLAPPING_REGION_DATES);
            }
        }
        return ordered;
    }

    private static void requirePeople(Integer women, Integer men) {
        if (women == null || men == null || women < 0 || men < 0) {
            throw new ApiException(CommonErrorCode.BAD_REQUEST);
        }
        if (women + men < 1) {
            throw new ApiException(TripRequestErrorCode.NO_PEOPLE);
        }
    }

    // 순위가 겹치면 어느 쪽이 먼저인지 알 수 없어서 중복은 거절.
    private static void requirePurposes(List<TripPurpose> purposes) {
        if (purposes == null || purposes.isEmpty()) {
            throw new ApiException(TripRequestErrorCode.NO_PURPOSE);
        }
        if (new LinkedHashSet<>(purposes).size() != purposes.size()) {
            throw new ApiException(TripRequestErrorCode.INVALID_PURPOSE);
        }
    }

    // 0원은 허용: '경비 상관없음'으로 쓰는 경우가 있어서.
    private static void requireBudget(Integer budgetPerPersonWon) {
        if (budgetPerPersonWon == null || budgetPerPersonWon < 0 || budgetPerPersonWon > MAX_BUDGET_PER_PERSON_WON) {
            throw new ApiException(TripRequestErrorCode.INVALID_BUDGET);
        }
    }

    private static void requireTransport(Set<Transport> excludedTransports) {
        if (excludedTransports.containsAll(EnumSet.allOf(Transport.class))) {
            throw new ApiException(TripRequestErrorCode.ALL_TRANSPORTS_EXCLUDED);
        }
    }

    private static String cleanNotes(String notes) {
        String clean = notes == null ? "" : notes.strip();
        if (clean.length() > MAX_NOTES_LENGTH) {
            throw new ApiException(TripRequestErrorCode.NOTES_TOO_LONG);
        }
        return clean;
    }

    private static List<TripClarification> cleanClarifications(List<TripClarification> clarifications, String notes) {
        if (clarifications == null || clarifications.isEmpty()) {
            return List.of();
        }
        if (clarifications.size() > MAX_CLARIFICATIONS) {
            throw new ApiException(TripRequestErrorCode.INVALID_CLARIFICATION);
        }
        String normalizedNotes = normalizeSpaces(notes);
        List<TripClarification> kept = new ArrayList<>();
        Set<String> quotes = new HashSet<>();
        for (TripClarification clarification : clarifications) {
            if (clarification == null) {
                throw new ApiException(TripRequestErrorCode.INVALID_CLARIFICATION);
            }
            String quote = normalizeSpaces(clarification.getQuote());
            String question = required(clarification.getQuestion(), TripClarification.MAX_QUESTION_LENGTH);
            String answer = required(clarification.getAnswer(), TripClarification.MAX_ANSWER_LENGTH);
            required(quote, TripClarification.MAX_QUOTE_LENGTH);
            if (normalizedNotes.contains(quote) && quotes.add(quote)) {
                kept.add(new TripClarification(quote, question, answer));
            }
        }
        return kept;
    }

    private static String required(String value, int maxLength) {
        String clean = value == null ? "" : value.strip();
        if (clean.isEmpty() || clean.length() > maxLength) {
            throw new ApiException(TripRequestErrorCode.INVALID_CLARIFICATION);
        }
        return clean;
    }

    public static String normalizeSpaces(String text) {
        return text == null ? "" : text.strip().replaceAll("\\s+", " ");
    }

    public Long getId() {
        return id;
    }

    public Long getGuestProfileId() {
        return guestProfileId;
    }

    public Long getSourceTripRequestId() {
        return sourceTripRequestId;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public int getWomen() {
        return women;
    }

    public int getMen() {
        return men;
    }

    public int getBudgetPerPersonWon() {
        return budgetPerPersonWon;
    }

    public String getNotes() {
        return notes;
    }

    public TripRequestStatus getStatus() {
        return status;
    }

    public LocalDateTime getAutoCloseAt() {
        return autoCloseAt;
    }

    public long getViewCount() {
        return viewCount;
    }

    public boolean isOwnedBy(Long guestProfileId) {
        return this.guestProfileId.equals(guestProfileId);
    }

    public LocalDateTime getClosedAt() {
        return closedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public List<TripPurpose> getPurposes() {
        return List.copyOf(purposes);
    }

    public Set<Transport> getExcludedTransports() {
        return Set.copyOf(excludedTransports);
    }

    public List<TripClarification> getClarifications() {
        return List.copyOf(clarifications);
    }

    public List<TripRequestRegion> getRegions() {
        return List.copyOf(regions);
    }
}
