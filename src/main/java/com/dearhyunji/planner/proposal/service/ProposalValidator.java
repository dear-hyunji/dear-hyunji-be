package com.dearhyunji.planner.proposal.service;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.dearhyunji.guest.triprequest.domain.Transport;
import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.domain.LibraryPlaceStatus;
import com.dearhyunji.planner.library.domain.OpeningHours;
import com.dearhyunji.planner.library.domain.PlaceVerificationStatus;
import com.dearhyunji.planner.library.service.port.OwnedPlaceReader;
import com.dearhyunji.planner.library.service.port.OwnedPlaceSnapshot;
import com.dearhyunji.planner.proposal.domain.DraftContent;
import com.dearhyunji.planner.proposal.domain.SlotSource;
import com.dearhyunji.planner.proposal.dto.ValidationResultResponse;
import com.dearhyunji.planner.proposal.dto.ValidationResultResponse.ItemValidation;
import com.dearhyunji.planner.proposal.dto.ValidationResultResponse.Step;
import com.dearhyunji.planner.proposal.service.assist.RouteEstimator;
import com.dearhyunji.planner.proposal.service.assist.SemanticCheck;
import com.dearhyunji.planner.proposal.service.assist.SemanticChecker;

/**
 * 제출 전 규칙 검증(F-VER-01). 판정은 코드로만 하고, 검증 화면과 제출이 같은 결과를 쓴다.
 * VIOLATION이 하나라도 있으면 제출할 수 없다(ADR-0005: 휴무 중복·운영 정보 미확인·확인 후 30일 초과·폐업 의심,
 * QA 1222: 앞 칸에서 오는 이동 시간 부족·바로 앞 칸과 같은 장소·같은 장소 하루 3번 초과·장소함에 적은 영업 시간 밖 방문).
 * AI 의미 검증(F-VER-04)은 대응 방법까지 검토해 남은 충돌을 CHECK로 붙이고 제출을 막는다. AI 확인 실패만으로는 막지 않는다.
 * 식약처 재료 대조는 아직 없다. 예산은 칸에 정보가 없어 검증하지 않는다.
 */
@Component
public class ProposalValidator {

    static final int CONFIRMATION_VALID_DAYS = 30;
    /** 같은 장소를 하루에 둘 수 있는 횟수. 내 일정(MyPlanService.MAX_VISITS_PER_PLACE)과 같다. */
    static final int MAX_SAME_PLACE_PER_DAY = 3;
    private static final String PASS = "PASS";
    private static final String VIOLATION = "VIOLATION";
    private static final String CHECK = "CHECK";
    private static final Map<ClosedDay, String> DAY_LABELS = Map.of(
            ClosedDay.MONDAY, "월", ClosedDay.TUESDAY, "화", ClosedDay.WEDNESDAY, "수", ClosedDay.THURSDAY, "목",
            ClosedDay.FRIDAY, "금", ClosedDay.SATURDAY, "토", ClosedDay.SUNDAY, "일");

    private final OwnedPlaceReader ownedPlaceReader;

    public ProposalValidator(OwnedPlaceReader ownedPlaceReader) {
        this.ownedPlaceReader = ownedPlaceReader;
    }

    /**
     * @param content  DraftAssembler가 방금 만든 작업본. 장소함 칸의 휴무·확인 시각은 이미 최신 장소함 값이다.
     * @param excluded 의뢰서에서 뺀 이동수단. 이동 시간은 동선 계산(RouteEstimator)과 같은 값으로 잰다.
     */
    public ValidationResultResponse validate(long plannerId, DraftContent content, SemanticCheck semantic,
            Set<Transport> excluded, LocalDateTime now) {
        Map<Long, OwnedPlaceSnapshot> places = libraryPlaces(plannerId, content);
        List<ItemValidation> items = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        int emptyDays = 0;
        int ruleViolations = 0;
        int statusViolations = 0;
        int aiChecks = 0;

        for (DraftContent.Day day : content.days()) {
            if (day.items().isEmpty()) {
                emptyDays++;
                problems.add("Day " + day.day() + "이 비어 있어요. 모든 날을 채워야 제출돼요.");
            }
            ClosedDay weekday = ClosedDay.valueOf(day.date().getDayOfWeek().name());
            Map<String, List<String>> dayReasons = dayReasons(day, excluded);
            for (DraftContent.Item item : day.items()) {
                OwnedPlaceSnapshot place = item.source() == SlotSource.LIBRARY
                        ? places.get(item.libraryPlaceId())
                        : null;
                List<String> reasons = new ArrayList<>();
                String statusReason = statusReason(place);
                if (statusReason != null) {
                    reasons.add(statusReason);
                    statusViolations++;
                }
                List<String> ruleReasons = ruleReasons(item, weekday, now);
                ruleReasons.addAll(dayReasons.getOrDefault(item.id(), List.of()));
                String hoursReason = hoursReason(item.hours(), weekday, item.time());
                if (hoursReason != null) {
                    ruleReasons.add(hoursReason);
                }
                if (!ruleReasons.isEmpty()) {
                    reasons.addAll(ruleReasons);
                    ruleViolations++;
                }
                if (!reasons.isEmpty()) {
                    // 규칙·영업 상태 위반이 먼저다. AI 판단은 위반을 덮거나 뒤집지 못한다.
                    items.add(new ItemValidation(item.id(), VIOLATION,
                            ruleReasons.isEmpty() ? "PUBLIC_DATA" : "RULE",
                            "위반 · " + String.join(" · ", reasons), false));
                    continue;
                }
                SemanticCheck.Flag flag = semantic.flags().get(item.id());
                if (flag == null) {
                    if (semantic.status() == SemanticCheck.Status.UNAVAILABLE) {
                        items.add(new ItemValidation(item.id(), CHECK, "AI", "AI 요청사항 미검증 · 운영 정보 확인", false));
                    } else if (semantic.status() == SemanticCheck.Status.CHECKED
                            && item.response() != null && !item.response().isBlank()) {
                        items.add(new ItemValidation(item.id(), PASS, "AI", "통과 · AI 판단 (대응 방법 확인)", false));
                    } else {
                        items.add(pass(item, place));
                    }
                } else {
                    aiChecks++;
                    items.add(new ItemValidation(item.id(), CHECK, "AI",
                            "확인 필요 · ‘" + flag.condition() + "’와 어긋날 수 있어요. " + flag.reason(), true));
                }
            }
        }

        int blindSum = content.blindPriceSum();
        // 작업본은 가린 칸이 있으면 이미 합계로 맞춰 있고, 가린 칸이 없으면 제출 때 0으로 맞추므로 여기서 막을 일은 거의 없다.
        if (blindSum > 0 && content.fullPrice() > blindSum) {
            problems.add("전체 열기 가격은 칸별 합계(" + blindSum + "도장) 이하여야 해요.");
        }
        long violatingItems = items.stream().filter(item -> VIOLATION.equals(item.kind())).count();
        if (violatingItems > 0) {
            // 규칙 위반과 영업 상태 위반(폐업·폐업 의심)을 합친 칸 수다.
            problems.add("위반 " + violatingItems + "건을 고쳐야 제출돼요.");
        }
        if (aiChecks > 0) {
            problems.add("AI 요청사항 충돌 " + aiChecks + "건을 해결해야 제출돼요. 계획이나 대응 방법을 수정한 뒤 다시 확인해 주세요.");
        }

        List<Step> steps = List.of(
                step("1 규칙 (일수·휴무·영업 시간·운영 정보·이동 시간·중복)", emptyDays + ruleViolations),
                step("2 영업 상태", statusViolations),
                semanticStep(semantic, aiChecks));
        return new ValidationResultResponse(items, steps, problems.isEmpty(), problems);
    }

    /** 미해결 충돌은 제출을 막지만, AI 확인 실패는 미검증 안내만 표시한다. */
    private static Step semanticStep(SemanticCheck semantic, int aiChecks) {
        String label = "3 AI 의미 검증";
        return switch (semantic.status()) {
            case NO_CONDITIONS -> new Step(label, "통과 (요청사항 없음)", PASS);
            case UNAVAILABLE -> new Step(label, unavailableMessage(semantic), CHECK,
                    semantic.unavailableReason().name(), semantic.retryAt());
            case CHECKED -> aiChecks > 0
                    ? new Step(label, "확인 필요 " + aiChecks, CHECK)
                    : new Step(label, "통과", PASS);
        };
    }

    private static String unavailableMessage(SemanticCheck semantic) {
        String reason = switch (semantic.unavailableReason()) {
            case RATE_LIMITED -> "시간당 " + SemanticChecker.CALLS_PER_WINDOW
                    + "회 한도에 도달했어요. 재시도 시점 이후 다시 확인해 주세요.";
            case CHECK_FAILED -> "AI 연결 또는 응답에 문제가 있어요. 잠시 후 다시 확인해 주세요.";
            case NOT_CHECKED -> "현재 작성 내용으로 검증한 결과가 없어요. 다시 확인해 주세요.";
        };
        return "AI 요청사항 검증을 완료하지 못했어요. " + reason + " 요청사항 충족 여부는 미검증 상태예요. "
                + (semantic.flags().isEmpty() ? "AI 검증 미완료만으로는 제출을 막지 않아요."
                        : "이전에 발견한 충돌이 남아 있어 제출할 수 없어요. 다시 확인해 해결 판정을 받아 주세요.");
    }

    /**
     * 30일은 방문일이 아니라 검증(제출) 시점 기준이다. 방문일 기준이면 30일보다 먼 여행은 오늘 다시 확인해도
     * 통과할 수 없다. 방문 직전 변동은 제출 전 재확인과 장소함 재검증 배치(폐업 의심)로 보완한다.
     */
    private static List<String> ruleReasons(DraftContent.Item item, ClosedDay weekday, LocalDateTime now) {
        List<String> reasons = new ArrayList<>();
        if (!item.operatingInfoConfirmed()) {
            reasons.add("운영 정보 미확인");
        } else if (!confirmationValid(true, item.closedDaysCheckedAt(), now)) {
            reasons.add("운영 정보 확인 후 " + CONFIRMATION_VALID_DAYS + "일 지남");
        }
        if (item.closedDays().contains(weekday)) {
            reasons.add("정기 휴무(" + DAY_LABELS.get(weekday) + ")");
        }
        return reasons;
    }

    /**
     * 칸 시작 시각이 장소함에 적은 그 요일 영업 시간 밖이면 위반이다. 전날 자정을 넘겨 여는 시간(예: 18:00~02:00)의
     * 새벽 구간도 영업으로 본다. 그 요일 시간을 적지 않았으면(모름) 따지지 않는다. 장소함 칸은 장소함 값,
     * 지도에서 바로 넣은 칸은 칸에 적은 값을 쓴다(작업본을 만들 때 채움).
     * 머무는 시간은 보지 않는다(마감 직전 시작은 여행자가 보고 판단).
     */
    static String hoursReason(Map<ClosedDay, OpeningHours> hours, ClosedDay weekday, String time) {
        Integer minutes = clockMinutes(time);
        if (hours == null || minutes == null || minutes >= 24 * 60) {
            return null;
        }
        OpeningHours today = hours.get(weekday);
        if (today == null) {
            return null;
        }
        LocalTime start = LocalTime.of(minutes / 60, minutes % 60);
        OpeningHours yesterday = hours.get(previous(weekday));
        if (today.coversSameDay(start) || (yesterday != null && yesterday.coversNextDayEarly(start))) {
            return null;
        }
        return "영업 시간 밖(" + DAY_LABELS.get(weekday) + " " + today.label() + ")";
    }

    private static ClosedDay previous(ClosedDay day) {
        ClosedDay[] days = ClosedDay.values();
        return days[(day.ordinal() + days.length - 1) % days.length];
    }

    /**
     * 같은 날 안에서 앞 칸과 견주어 정하는 위반. 칸 ID별 이유다.
     * <ul>
     *   <li>이동 시간 부족: 앞 칸 시작부터 이 칸 시작까지가 추정 이동 시간보다 짧다. 같은 시각·앞 칸보다 이른 시각도 여기에 걸린다.
     *       머무는 시간은 보지 않는다(여유 시간은 여행자가 보고 판단). 좌표나 이동수단을 못 정하면 따지지 않는다.</li>
     *   <li>같은 장소 반복: 같은 카카오 장소는 하루 {@value #MAX_SAME_PLACE_PER_DAY}번까지 둘 수 있다(해변 낮·밤, 숙소 짐 풀기·돌아와 쉬기).
 *       바로 앞 칸과 같은 장소이거나, 그날 {@value #MAX_SAME_PLACE_PER_DAY}번을 넘는 칸은 위반이다. 내 일정과 같은 기준이다.</li>
     * </ul>
     */
    private static Map<String, List<String>> dayReasons(DraftContent.Day day, Set<Transport> excluded) {
        Map<String, List<String>> reasons = new HashMap<>();
        Map<String, Integer> visits = new HashMap<>();
        List<DraftContent.Item> items = day.items();
        for (int i = 0; i < items.size(); i++) {
            DraftContent.Item item = items.get(i);
            String placeId = kakaoPlaceId(item);
            if (placeId != null) {
                int count = visits.merge(placeId, 1, Integer::sum);
                if (i > 0 && placeId.equals(kakaoPlaceId(items.get(i - 1)))) {
                    reasons.computeIfAbsent(item.id(), id -> new ArrayList<>()).add("바로 앞 칸과 같은 장소");
                } else if (count > MAX_SAME_PLACE_PER_DAY) {
                    reasons.computeIfAbsent(item.id(), id -> new ArrayList<>())
                            .add("같은 장소는 하루 " + MAX_SAME_PLACE_PER_DAY + "번까지");
                }
            }
            if (i == 0) {
                continue;
            }
            String shortage = travelShortage(items.get(i - 1), item, excluded);
            if (shortage != null) {
                reasons.computeIfAbsent(item.id(), id -> new ArrayList<>()).add(shortage);
            }
        }
        return reasons;
    }

    private static String kakaoPlaceId(DraftContent.Item item) {
        return item.place() == null ? null : item.place().kakaoPlaceId();
    }

    private static String travelShortage(DraftContent.Item previous, DraftContent.Item item, Set<Transport> excluded) {
        Integer from = clockMinutes(previous.time());
        Integer to = clockMinutes(item.time());
        if (from == null || to == null) {
            return null;
        }
        int gap = to - from;
        if (gap <= 0) {
            return gap == 0 ? "앞 칸과 같은 시각" : "앞 칸보다 이른 시각";
        }
        if (previous.place() == null || item.place() == null) {
            return null;
        }
        OptionalInt need = RouteEstimator.minutes(stop(previous.place()), stop(item.place()), excluded);
        if (need.isEmpty() || gap >= need.getAsInt()) {
            return null;
        }
        return "이동 시간 부족(앞 칸에서 약 " + need.getAsInt() + "분, " + gap + "분 뒤 시작)";
    }

    private static RouteEstimator.Stop stop(DraftContent.Place place) {
        return new RouteEstimator.Stop(place.latitude(), place.longitude());
    }

    /** "09:30" → 570. 형식이 다르면 null. */
    static Integer clockMinutes(String time) {
        if (time == null || !time.matches("\\d{1,2}:\\d{2}")) {
            return null;
        }
        String[] parts = time.split(":");
        return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
    }

    /** 운영 정보를 확인했고 확인한 지 30일이 지나지 않았으면 이 규칙에 걸리지 않는다. AI 장소 추천도 같은 기준을 쓴다. */
    public static boolean confirmationValid(boolean confirmed, LocalDateTime checkedAt, LocalDateTime now) {
        return confirmed && checkedAt != null && !now.isAfter(checkedAt.plusDays(CONFIRMATION_VALID_DAYS));
    }

    private static String statusReason(OwnedPlaceSnapshot place) {
        if (place == null) {
            return null;
        }
        if (place.status() == LibraryPlaceStatus.CLOSED) {
            return "폐업한 장소";
        }
        if (place.status() == LibraryPlaceStatus.SUSPECT_CLOSED) {
            return "폐업 의심 장소";
        }
        return null;
    }

    private static ItemValidation pass(DraftContent.Item item, OwnedPlaceSnapshot place) {
        boolean publicData = place != null && place.verificationStatus() == PlaceVerificationStatus.PUBLIC_DATA_VERIFIED;
        return publicData
                ? new ItemValidation(item.id(), PASS, "PUBLIC_DATA", "통과 · 공공데이터 기준", false)
                : new ItemValidation(item.id(), PASS, "RULE", "통과 · 운영 정보 확인", false);
    }

    private static Step step(String label, int violations) {
        return violations > 0
                ? new Step(label, "위반 " + violations, VIOLATION)
                : new Step(label, "통과", PASS);
    }

    /** 칸 ID별 공공데이터(인허가) 확인 상태. 제출 때 칸에 남긴다. 장소함에 없거나 지금 쓸 수 없는 장소는 KAKAO_ONLY. */
    public Map<String, PlaceVerificationStatus> verifications(long plannerId, DraftContent content) {
        Map<Long, OwnedPlaceSnapshot> places = libraryPlaces(plannerId, content);
        Map<String, PlaceVerificationStatus> result = new HashMap<>();
        for (DraftContent.Item item : content.allItems()) {
            OwnedPlaceSnapshot place = item.source() == SlotSource.LIBRARY ? places.get(item.libraryPlaceId()) : null;
            result.put(item.id(), place == null ? PlaceVerificationStatus.KAKAO_ONLY : place.verificationStatus());
        }
        return result;
    }

    /** 영업 상태·공공데이터 확인 여부는 작업본에 저장하지 않으므로 검증할 때 장소함에서 지금 값을 읽는다. */
    private Map<Long, OwnedPlaceSnapshot> libraryPlaces(long plannerId, DraftContent content) {
        Set<Long> ids = new LinkedHashSet<>();
        for (DraftContent.Item item : content.allItems()) {
            if (item.source() == SlotSource.LIBRARY) {
                ids.add(item.libraryPlaceId());
            }
        }
        Map<Long, OwnedPlaceSnapshot> places = new HashMap<>();
        if (!ids.isEmpty()) {
            ownedPlaceReader.getOwnedActivePlaces(plannerId, List.copyOf(ids))
                    .forEach(place -> places.put(place.libraryPlaceId(), place));
        }
        return places;
    }
}
