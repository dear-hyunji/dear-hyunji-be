package com.dearhyunji.planner.proposal.service.draft;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.guest.triprequest.service.port.TripRequestView;
import com.dearhyunji.planner.library.client.KakaoPlaceSnapshot;
import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.ClosedDaysSource;
import com.dearhyunji.planner.library.domain.PlaceLibraryErrorCode;
import com.dearhyunji.planner.library.domain.OpeningHours;
import com.dearhyunji.planner.library.dto.ClosedDayValues;
import com.dearhyunji.planner.library.dto.OpeningHoursValue;
import com.dearhyunji.planner.library.dto.PlaceCategoryValue;
import com.dearhyunji.planner.library.service.port.OwnedPlaceReader;
import com.dearhyunji.planner.library.service.port.OwnedPlaceSnapshot;
import com.dearhyunji.planner.library.service.port.PlaceSelectionVerifier;
import com.dearhyunji.planner.proposal.domain.DraftContent;
import com.dearhyunji.planner.proposal.domain.ProposalErrorCode;
import com.dearhyunji.planner.proposal.domain.SlotSource;
import com.dearhyunji.planner.proposal.dto.ProposalDraftDto;
import com.dearhyunji.planner.proposal.dto.ProposalDraftDto.DraftDayDto;
import com.dearhyunji.planner.proposal.dto.ProposalDraftDto.DraftItemDto;

/**
 * 프론트가 보낸 ProposalDraft를 서버 작업본(DraftContent)으로 바꾼다.
 * 장소 정보는 요청 값을 믿지 않고 장소함(OwnedPlaceReader)과 카카오 검색 토큰(PlaceSelectionVerifier)으로 채운다.
 */
@Component
public class DraftAssembler {

    public static final int MAX_ITEMS_PER_DAY = 12;
    public static final int MAX_PRICE = 10;
    public static final int MAX_FULL_PRICE = 10_000;
    static final int MAX_ITEM_ID_LENGTH = 50;
    static final int MAX_MEMO_LENGTH = 500;
    static final int MAX_HINT_LENGTH = 100;
    static final int MAX_RESPONSE_LENGTH = 500;
    private static final Pattern TIME = Pattern.compile("([01]\\d|2[0-3]):[0-5]\\d");
    private static final Set<String> MEALS = Set.of("아침", "점심", "저녁");

    private final OwnedPlaceReader ownedPlaceReader;
    private final PlaceSelectionVerifier placeSelectionVerifier;

    public DraftAssembler(OwnedPlaceReader ownedPlaceReader, PlaceSelectionVerifier placeSelectionVerifier) {
        this.ownedPlaceReader = ownedPlaceReader;
        this.placeSelectionVerifier = placeSelectionVerifier;
    }

    /**
     * @param dates    의뢰서 권역 줄 기간의 날짜. Day 1부터 차례대로 맞아야 한다.
     * @param previous 직전 작업본. KAKAO_DIRECT 칸은 토큰 없이 다시 저장할 때 여기서 장소 snapshot을 이어 받는다.
     */
    public DraftContent assemble(long plannerId, ProposalDraftDto request, List<LocalDate> dates,
            DraftContent previous, LocalDateTime now) {
        List<DraftDayDto> days = request.days();
        if (days == null || days.size() != dates.size()) {
            throw invalid("의뢰서 일정이 바뀌었어요. 새로고침한 뒤 다시 저장해 주세요.");
        }
        Map<Long, OwnedPlaceSnapshot> ownedPlaces = ownedPlaces(plannerId, days);
        Map<String, DraftContent.Item> previousItems = previousItems(previous);
        Set<String> itemIds = new HashSet<>();

        List<DraftContent.Day> assembled = new ArrayList<>();
        for (int i = 0; i < days.size(); i++) {
            DraftDayDto day = days.get(i);
            if (day == null || !Objects.equals(day.day(), i + 1) || !dates.get(i).equals(parseDate(day.date()))) {
                throw invalid("의뢰서 일정이 바뀌었어요. 새로고침한 뒤 다시 저장해 주세요.");
            }
            List<DraftItemDto> items = day.items() == null ? List.of() : day.items();
            if (items.size() > MAX_ITEMS_PER_DAY) {
                throw invalid("하루에 장소는 " + MAX_ITEMS_PER_DAY + "곳까지 넣을 수 있어요.");
            }
            List<DraftContent.Item> assembledItems = new ArrayList<>();
            for (DraftItemDto item : items) {
                if (item == null) {
                    throw invalid("빈 칸이 있어요.");
                }
                String id = requireText(item.id(), MAX_ITEM_ID_LENGTH, "칸 ID가 올바르지 않아요.");
                if (!itemIds.add(id)) {
                    throw invalid("칸 ID가 겹쳐요.");
                }
                assembledItems.add(item(id, item, ownedPlaces, previousItems.get(id), now));
            }
            assembled.add(new DraftContent.Day(i + 1, dates.get(i), assembledItems));
        }

        int fullPrice = request.fullPrice() == null ? 0 : request.fullPrice();
        if (fullPrice < 0 || fullPrice > MAX_FULL_PRICE) {
            throw invalid("전체 열기 가격이 올바르지 않아요.");
        }
        DraftContent content = new DraftContent(fullPrice, assembled);
        // 칸 가격을 줄여 전체 열기 가격이 칸별 합계보다 커지면 합계로 맞춘다(QA 1222). 가린 칸이 아직 없을 때는 맞추지 않는다.
        // 가린 칸을 고르기 전에 정한 가격이 임시저장마다 0으로 지워지지 않게 하려는 것이고, 제출 때는 0으로도 맞춘다.
        return content.blindPriceSum() > 0 ? content.withFullPriceCapped() : content;
    }

    /** 권역의 여행 날짜 목록. 작업본의 Day 날짜는 이것과 같아야 assemble이 받는다. */
    public static List<LocalDate> dates(TripRequestView view) {
        return dates(view.regionStartDate(), view.regionEndDate());
    }

    public static List<LocalDate> dates(LocalDate startDate, LocalDate endDate) {
        return startDate.datesUntil(endDate.plusDays(1)).toList();
    }

    public ProposalDraftDto toDto(Long proposalId, long tripRequestId, DraftContent content, boolean locked) {
        List<DraftDayDto> days = content.days().stream()
                .map(day -> new DraftDayDto(day.day(), day.date().toString(),
                        day.items().stream().map(DraftAssembler::toDto).toList()))
                .toList();
        return new ProposalDraftDto(proposalId == null ? null : String.valueOf(proposalId),
                String.valueOf(tripRequestId), days, content.fullPrice(), locked, content.notice());
    }

    private static DraftItemDto toDto(DraftContent.Item item) {
        DraftContent.Place place = item.place();
        return new DraftItemDto(
                item.id(),
                item.source().name(),
                item.libraryPlaceId() == null ? null : String.valueOf(item.libraryPlaceId()),
                null,
                place.kakaoPlaceId(),
                place.name(),
                PlaceCategoryValue.from(place.category()),
                item.time(),
                item.meal(),
                item.memo(),
                item.blind(),
                item.ownerRecommended(),
                item.price(),
                item.hint(),
                item.response(),
                ClosedDayValues.sorted(item.closedDays()).stream().map(Enum::name).toList(),
                item.operatingInfoConfirmed(),
                OpeningHoursValue.sorted(item.hours()),
                place.latitude(),
                place.longitude());
    }

    private DraftContent.Item item(String id, DraftItemDto request, Map<Long, OwnedPlaceSnapshot> ownedPlaces,
            DraftContent.Item previous, LocalDateTime now) {
        SlotSource source = parseSource(request.source());
        String time = request.time();
        if (time == null || !TIME.matcher(time).matches()) {
            throw invalid("방문 시각은 HH:mm 형식으로 넣어 주세요.");
        }
        String meal = request.meal() == null || request.meal().isBlank() ? null : request.meal();
        if (meal != null && !MEALS.contains(meal)) {
            throw invalid("끼니는 아침, 점심, 저녁 중에서 골라 주세요.");
        }
        String memo = optionalText(request.memo(), MAX_MEMO_LENGTH, "추천 문구는 500자까지 쓸 수 있어요.");
        String response = optionalText(request.response(), MAX_RESPONSE_LENGTH, "대응 내용은 500자까지 쓸 수 있어요.");
        boolean blind = Boolean.TRUE.equals(request.blind());
        int price = request.price() == null ? 0 : request.price();
        if (price < 0 || price > MAX_PRICE) {
            throw invalid("칸 가격은 0~" + MAX_PRICE + "도장이에요.");
        }
        // 공개 칸에는 가격과 힌트가 없다. 저장할 때 서버가 정리해 응답으로 돌려준다.
        String hint = blind ? optionalText(request.hint(), MAX_HINT_LENGTH, "힌트는 100자까지 쓸 수 있어요.") : "";
        if (!blind) {
            price = 0;
        }
        boolean ownerRecommended = Boolean.TRUE.equals(request.ownerRecommended());

        if (source == SlotSource.LIBRARY) {
            OwnedPlaceSnapshot owned = ownedPlaces.get(parsePlaceId(request.placeId()));
            DraftContent.Place place = new DraftContent.Place(owned.kakaoPlaceId(), owned.name(), owned.category(),
                    owned.phone(), owned.addressName(), owned.roadAddressName(), owned.longitude(), owned.latitude(),
                    owned.placeUrl());
            return new DraftContent.Item(id, source, owned.libraryPlaceId(), place, owned.closedDays(),
                    owned.closedDaysSource() == ClosedDaysSource.PLANNER_CONFIRMED, owned.closedDaysCheckedAt(),
                    time, meal, memo, blind, ownerRecommended, price, hint, response,
                    DraftContent.Hours.from(owned.openingHours()));
        }

        DraftContent.Place place = kakaoDirectPlace(request, previous);
        if (request.operatingInfoConfirmed() == null) {
            throw invalid("운영 정보 확인 여부를 골라 주세요.");
        }
        boolean confirmed = request.operatingInfoConfirmed();
        Set<ClosedDay> closedDays = ClosedDayValues.parse(request.closedDays() == null ? List.of() : request.closedDays());
        if (!confirmed && !closedDays.isEmpty()) {
            throw new ApiException(PlaceLibraryErrorCode.INVALID_CLOSED_DAYS);
        }
        Map<ClosedDay, DraftContent.Hours> openingHours = directHours(request, previous, place, closedDays, confirmed);
        LocalDateTime checkedAt = null;
        if (confirmed) {
            // 같은 장소의 같은 확인 내용을 다시 저장하면 확인 시각을 유지한다. 내용이 바뀌면 지금 다시 확인한 것이다.
            boolean unchanged = previous != null && previous.source() == SlotSource.KAKAO_DIRECT
                    && previous.operatingInfoConfirmed()
                    && previous.place().kakaoPlaceId().equals(place.kakaoPlaceId())
                    && previous.closedDays().equals(closedDays)
                    && previous.openingHours().equals(openingHours);
            checkedAt = unchanged ? previous.closedDaysCheckedAt() : now;
        }
        return new DraftContent.Item(id, source, null, place, closedDays, confirmed, checkedAt,
                time, meal, memo, blind, ownerRecommended, price, hint, response, openingHours);
    }

    /**
     * 장소함과 같은 규칙: 운영 정보를 확인했을 때만 받고, 정기 휴무 요일의 시간은 버린다.
     * 빼면(null) 같은 칸·같은 장소로 저장한 값을 이어 쓴다(영업 시간을 모르는 화면이 지우지 않게).
     */
    private static Map<ClosedDay, DraftContent.Hours> directHours(DraftItemDto request, DraftContent.Item previous,
            DraftContent.Place place, Set<ClosedDay> closedDays, boolean confirmed) {
        Map<ClosedDay, OpeningHours> parsed = OpeningHoursValue.parse(request.openingHours());
        if (parsed == null) {
            boolean samePlace = previous != null && previous.source() == SlotSource.KAKAO_DIRECT
                    && previous.place().kakaoPlaceId().equals(place.kakaoPlaceId());
            parsed = samePlace ? previous.hours() : Map.of();
        } else if (!confirmed && !parsed.isEmpty()) {
            throw new ApiException(PlaceLibraryErrorCode.INVALID_OPENING_HOURS);
        }
        if (!confirmed) {
            return Map.of();
        }
        Map<ClosedDay, OpeningHours> kept = new HashMap<>(parsed);
        kept.keySet().removeAll(closedDays);
        return DraftContent.Hours.from(kept);
    }

    private DraftContent.Place kakaoDirectPlace(DraftItemDto request, DraftContent.Item previous) {
        if (request.placeToken() != null && !request.placeToken().isBlank()) {
            KakaoPlaceSnapshot snapshot = placeSelectionVerifier.verify(request.placeToken());
            return new DraftContent.Place(snapshot.kakaoPlaceId(), snapshot.name(), snapshot.category(),
                    snapshot.phone(), snapshot.addressName(), snapshot.roadAddressName(), snapshot.longitude(),
                    snapshot.latitude(), snapshot.placeUrl());
        }
        // 토큰 원문은 저장하지 않으므로 이미 저장한 칸은 같은 칸 ID·카카오 ID로 이전 snapshot을 이어 쓴다(ADR-0005 9절).
        if (previous != null && previous.source() == SlotSource.KAKAO_DIRECT
                && previous.place().kakaoPlaceId().equals(request.kakaoId())) {
            return previous.place();
        }
        throw new ApiException(ProposalErrorCode.MAP_PLACE_REQUIRED);
    }

    private Map<Long, OwnedPlaceSnapshot> ownedPlaces(long plannerId, List<DraftDayDto> days) {
        Set<Long> ids = new LinkedHashSet<>();
        for (DraftDayDto day : days) {
            if (day == null || day.items() == null) {
                continue;
            }
            for (DraftItemDto item : day.items()) {
                if (item != null && parseSource(item.source()) == SlotSource.LIBRARY) {
                    ids.add(parsePlaceId(item.placeId()));
                }
            }
        }
        if (ids.isEmpty()) {
            return Map.of();
        }
        // 하나라도 남의 것·보관 해제·없음이면 LIBRARY_PLACE_NOT_FOUND로 전체 실패한다.
        Map<Long, OwnedPlaceSnapshot> owned = new HashMap<>();
        for (OwnedPlaceSnapshot place : ownedPlaceReader.getOwnedActivePlaces(plannerId, List.copyOf(ids))) {
            owned.put(place.libraryPlaceId(), place);
        }
        return owned;
    }

    private static Map<String, DraftContent.Item> previousItems(DraftContent previous) {
        Map<String, DraftContent.Item> items = new HashMap<>();
        if (previous != null) {
            previous.allItems().forEach(item -> items.put(item.id(), item));
        }
        return items;
    }

    private static SlotSource parseSource(String value) {
        if ("LIBRARY".equals(value)) {
            return SlotSource.LIBRARY;
        }
        if ("KAKAO_DIRECT".equals(value)) {
            return SlotSource.KAKAO_DIRECT;
        }
        throw invalid("장소 출처는 LIBRARY 또는 KAKAO_DIRECT예요.");
    }

    private static long parsePlaceId(String value) {
        if (value == null || value.isBlank()) {
            throw new ApiException(ProposalErrorCode.MAP_PLACE_REQUIRED);
        }
        try {
            long id = Long.parseLong(value);
            if (id <= 0) {
                throw new NumberFormatException();
            }
            return id;
        } catch (NumberFormatException invalidId) {
            throw new ApiException(PlaceLibraryErrorCode.LIBRARY_PLACE_NOT_FOUND);
        }
    }

    private static LocalDate parseDate(String value) {
        try {
            return value == null ? null : LocalDate.parse(value);
        } catch (DateTimeParseException invalidDate) {
            return null;
        }
    }

    private static String requireText(String value, int maxLength, String message) {
        if (value == null || value.isBlank() || value.length() > maxLength) {
            throw invalid(message);
        }
        return value;
    }

    private static String optionalText(String value, int maxLength, String message) {
        if (value == null) {
            return "";
        }
        if (value.length() > maxLength) {
            throw invalid(message);
        }
        return value;
    }

    private static ApiException invalid(String message) {
        return new ApiException(ProposalErrorCode.INVALID_PROPOSAL_DRAFT.withMessage(message));
    }
}
