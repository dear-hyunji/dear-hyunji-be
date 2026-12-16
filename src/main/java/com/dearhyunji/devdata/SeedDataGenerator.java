package com.dearhyunji.devdata;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.idempotency.IdempotencyKey;
import com.dearhyunji.guest.payment.service.PaymentService;
import com.dearhyunji.guest.profile.dto.SetupRequest;
import com.dearhyunji.guest.profile.service.GuestSetupService;
import com.dearhyunji.guest.proposal.service.UnlockService;
import com.dearhyunji.guest.review.dto.ReviewRequest;
import com.dearhyunji.guest.review.service.ReviewService;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.guest.wallet.domain.WalletErrorCode;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.profile.service.PlannerProfileService;
import com.dearhyunji.planner.proposal.domain.DraftContent;
import com.dearhyunji.planner.proposal.domain.SlotSource;
import com.dearhyunji.planner.proposal.service.draft.DraftContentCodec;

/**
 * 시연·측정용 합성 데이터를 실제 서비스로 만든다(충전·의뢰서·열람·후기). 원장과 잔액이 실제 흐름과 같게 쌓인다.
 * 제안서는 Proposal 서비스로 만들려면 장소함·draft가 필요해 제출본 행만 직접 넣는다.
 * 계정은 mock-login의 user 값(seed-guest-01, seed-planner-01 …)으로 로그인할 수 있다.
 */
@Component
@Profile("(local | test | seed) & !prod")
public class SeedDataGenerator {

    static final String GUEST_PREFIX = "seed-guest-";
    static final String PLANNER_PREFIX = "seed-planner-";
    private static final String MOCK_PREFIX = "mock:";

    private static final Logger log = LoggerFactory.getLogger(SeedDataGenerator.class);

    private static final List<String> PURPOSES = List.of(
            "관광", "덕질", "쇼핑", "효도", "힐링", "데이트", "먹거리", "호캉스", "액티비티");
    private static final List<String> TRANSPORTS = List.of("렌터카", "택시", "자차", "자전거");
    private static final List<String> NOTES = List.of(
            "매운 거 잘 못 먹어요. 조용한 카페 좋아해요.",
            "부모님 모시고 가요. 많이 안 걷고 싶어요.",
            "현지인만 아는 밥집 위주로 부탁드려요.",
            "사진 찍기 좋은 곳이면 좋겠어요.",
            "아이랑 같이 가요. 유모차 들어가는 곳이면 좋아요.",
            "");
    private static final List<String> NICKNAMES = List.of(
            "바다유빈", "산책러", "맛집탐방", "여행초보", "느긋한곰", "주말여행", "카페순례", "효도여행");

    private static final Map<String, List<String>> PLACES = new LinkedHashMap<>();

    static {
        PLACES.put("RESTAURANT", List.of("골목 국밥집", "항구 횟집", "할머니 손칼국수", "시장 순대국", "솥밥 정식"));
        PLACES.put("CAFE", List.of("바다 앞 로스터리", "한옥 찻집", "언덕 위 베이커리", "책방 카페"));
        PLACES.put("ATTRACTION", List.of("해안 산책로", "옛 등대", "전망대 공원", "벽화 골목"));
        PLACES.put("ACTIVITY", List.of("카약 체험", "도자기 공방", "자전거 대여소"));
        PLACES.put("SHOPPING", List.of("중앙 시장", "소품 편집숍"));
        PLACES.put("ACCOMMODATION", List.of("바닷가 민박", "한옥 스테이"));
    }

    private final AccountLinkService accountLinkService;
    private final GuestSetupService guestSetupService;
    private final PlannerProfileService plannerProfileService;
    private final PaymentService paymentService;
    private final TripRequestCommandService tripRequestCommandService;
    private final UnlockService unlockService;
    private final ReviewService reviewService;
    private final DraftContentCodec draftContentCodec;
    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    public SeedDataGenerator(AccountLinkService accountLinkService,
            GuestSetupService guestSetupService,
            PlannerProfileService plannerProfileService,
            PaymentService paymentService,
            TripRequestCommandService tripRequestCommandService,
            UnlockService unlockService,
            ReviewService reviewService,
            DraftContentCodec draftContentCodec,
            JdbcTemplate jdbcTemplate,
            Clock clock) {
        this.accountLinkService = accountLinkService;
        this.guestSetupService = guestSetupService;
        this.plannerProfileService = plannerProfileService;
        this.paymentService = paymentService;
        this.tripRequestCommandService = tripRequestCommandService;
        this.unlockService = unlockService;
        this.reviewService = reviewService;
        this.draftContentCodec = draftContentCodec;
        this.jdbcTemplate = jdbcTemplate;
        this.clock = clock;
    }

    public SeedResult generate(SeedOptions options) {
        if (alreadySeeded(options.prefix())) {
            log.info("합성 데이터가 이미 있어 건너뜀 (prefix={})", options.prefix());
            return SeedResult.alreadySeeded();
        }
        Random random = new Random(options.randomSeed());
        List<Long> zones = zones(options.zones());
        LocalDate today = LocalDate.now(clock);
        List<String> packages = jdbcTemplate.queryForList(
                "select id from charge_packages where active = true order by display_order", Long.class)
                .stream().map(String::valueOf).toList();

        Map<Long, List<Long>> plannersByZone = new LinkedHashMap<>();
        for (int i = 1; i <= options.planners(); i++) {
            long zone = zones.get((i - 1) % zones.size());
            long accountId = account(AuthProvider.NAVER, options.prefix() + PLANNER_PREFIX + two(i));
            long plannerId = plannerProfileService.onboard(accountId, zone).plannerId();
            plannersByZone.computeIfAbsent(zone, z -> new ArrayList<>()).add(plannerId);
        }

        int payments = 0;
        int requests = 0;
        int proposals = 0;
        int unlocks = 0;
        int reviews = 0;
        for (int g = 1; g <= options.guests(); g++) {
            String user = options.prefix() + GUEST_PREFIX + two(g);
            long accountId = account(AuthProvider.GOOGLE, user);
            long homeZone = zones.get(random.nextInt(zones.size()));
            guestSetupService.setUp(accountId, new SetupRequest(NICKNAMES.get(g % NICKNAMES.size()) + g,
                    String.valueOf(homeZone), true, true, true, random.nextBoolean()));
            int charges = 1 + random.nextInt(2);
            for (int c = 1; c <= charges; c++) {
                paymentService.pay(accountId, IdempotencyKey.from(user + "-pay-" + c),
                        packages.get(random.nextInt(packages.size())));
                payments++;
            }
            for (int r = 1; r <= options.requestsPerGuest(); r++) {
                long zone = zones.get(random.nextInt(zones.size()));
                LocalDate start = today.plusDays(5 + random.nextInt(40));
                int nights = 1 + random.nextInt(2);
                long requestId = tripRequestCommandService.create(accountId, new TripRequestInput(
                        List.of(new TripRegionInput(String.valueOf(zone), start, start.plusDays(nights))),
                        random.nextInt(3), 1 + random.nextInt(2), pick(random, PURPOSES, 1 + random.nextInt(3)),
                        (5 + random.nextInt(16)) * 10_000, pick(random, TRANSPORTS, random.nextInt(2)),
                        NOTES.get(random.nextInt(NOTES.size())), List.of(), null));
                requests++;
                List<Long> planners = new ArrayList<>(plannersByZone.getOrDefault(zone, List.of()));
                Collections.shuffle(planners, random);
                int proposalCount = Math.min(planners.size(), random.nextInt(4));
                List<Long> requestProposals = new ArrayList<>();
                for (int p = 0; p < proposalCount; p++) {
                    requestProposals.add(proposal(random, requestId, zone, planners.get(p), start, nights));
                    proposals++;
                }
                boolean pastTrip = random.nextInt(3) == 0;
                for (int p = 0; p < requestProposals.size(); p++) {
                    long proposalId = requestProposals.get(p);
                    String key = user + "-r" + r + "-p" + p;
                    if (p == 0 || random.nextBoolean()) {
                        unlocks += unlockAll(accountId, key, proposalId);
                    } else if (random.nextBoolean()) {
                        unlocks += unlockFirstBlindSlot(accountId, key, proposalId);
                    }
                }
                if (pastTrip && !requestProposals.isEmpty()) {
                    endTrip(requestId, today.minusDays(1 + random.nextInt(5)), nights);
                    reviews += reviewAll(random, accountId, requestProposals);
                }
            }
        }
        SeedResult result = new SeedResult(false, options.planners(), options.guests(), payments, requests,
                proposals, unlocks, reviews);
        log.info("합성 데이터 생성: {}", result);
        return result;
    }

    private int unlockAll(long accountId, String key, long proposalId) {
        try {
            unlockService.unlockAll(accountId, IdempotencyKey.from(key + "-all"), proposalId);
            return 1;
        } catch (ApiException e) {
            if (e.errorCode() == WalletErrorCode.INSUFFICIENT_STAMPS) {
                return 0;
            }
            throw e;
        }
    }

    private int unlockFirstBlindSlot(long accountId, String key, long proposalId) {
        List<Long> blind = jdbcTemplate.queryForList(
                "select id from proposal_slots where proposal_id = ? and blind = true order by id", Long.class,
                proposalId);
        if (blind.isEmpty()) {
            return 0;
        }
        try {
            unlockService.unlockSlot(accountId, IdempotencyKey.from(key + "-slot"), proposalId, blind.getFirst());
            return 1;
        } catch (ApiException e) {
            if (e.errorCode() == WalletErrorCode.INSUFFICIENT_STAMPS) {
                return 0;
            }
            throw e;
        }
    }

    private boolean alreadySeeded(String prefix) {
        Integer count = jdbcTemplate.queryForObject(
                "select count(*) from oauth_identities where provider_id = ?", Integer.class,
                MOCK_PREFIX + prefix + GUEST_PREFIX + two(1));
        return count != null && count > 0;
    }

    private List<Long> zones(int limit) {
        return jdbcTemplate.queryForList("""
                select z.id from regions z join regions g on g.id = z.parent_id
                where z.type = 'TRAVEL_ZONE' and z.active = true and g.active = true
                order by z.id limit ?
                """, Long.class, limit);
    }

    private long account(AuthProvider provider, String user) {
        return accountLinkService.findOrCreateAccount(provider, MOCK_PREFIX + user);
    }

    private long proposal(Random random, long requestId, long zone, long plannerId, LocalDate start, int nights) {
        long rowId = jdbcTemplate.queryForObject(
                "select id from trip_request_regions where trip_request_id = ? and region_id = ?", Long.class,
                requestId, zone);
        LocalDateTime now = LocalDateTime.now(clock);
        jdbcTemplate.update("""
                insert into proposals (planner_id, trip_request_id, trip_request_region_id, region_id, status,
                    full_price, draft_content, first_submitted_at, submitted_at, created_at, updated_at)
                values (?, ?, ?, ?, 'SUBMITTED', 0, '{}', ?, ?, ?, ?)
                """, plannerId, requestId, rowId, zone, now, now, now, now);
        long proposalId = jdbcTemplate.queryForObject(
                "select id from proposals where trip_request_region_id = ? and planner_id = ?", Long.class,
                rowId, plannerId);
        BigDecimal baseLat = new BigDecimal("33.2").add(BigDecimal.valueOf((zone % 30) * 0.15));
        BigDecimal baseLng = new BigDecimal("126.3").add(BigDecimal.valueOf((zone % 17) * 0.2));
        int blindSum = 0;
        List<String> categories = new ArrayList<>(PLACES.keySet());
        for (int day = 1; day <= nights + 1; day++) {
            int slots = 2 + random.nextInt(3);
            for (int order = 1; order <= slots; order++) {
                String category = day <= nights && order == slots ? "ACCOMMODATION"
                        : categories.get(random.nextInt(categories.size() - 1));
                List<String> names = PLACES.get(category);
                String name = names.get(random.nextInt(names.size()));
                boolean blind = random.nextInt(3) > 0;
                int price = blind ? 1 + random.nextInt(5) : 0;
                blindSum += price;
                jdbcTemplate.update("""
                        insert into proposal_slots (proposal_id, day_no, visit_date, sort_order, source,
                            kakao_place_id, name, category, address_name, longitude, latitude, place_url,
                            closed_days_source, visit_time, note, blind, owner_recommended, price, hint, response,
                            created_at)
                        values (?, ?, ?, ?, 'KAKAO_DIRECT', ?, ?, ?, ?, ?, ?, ?, 'UNCONFIRMED', ?, ?, ?, ?, ?, ?, '', ?)
                        """,
                        proposalId, day, start.plusDays(day - 1L), order,
                        "seed-" + proposalId + "-" + day + "-" + order, name, category, "합성 주소 " + order,
                        jitter(random, baseLng), jitter(random, baseLat), "https://place.map.kakao.com/0",
                        String.format("%02d:00", 8 + order * 3), "현지가 자주 가는 곳이에요.", blind,
                        random.nextInt(5) == 0, price, blind ? hint(category) : "", now);
            }
        }
        int fullPrice = Math.max(blindSum > 0 ? 1 : 0, blindSum - random.nextInt(3));
        jdbcTemplate.update("update proposals set full_price = ? where id = ?", fullPrice, proposalId);
        writeDraft(proposalId);
        return proposalId;
    }

    private void writeDraft(long proposalId) {
        int fullPrice = jdbcTemplate.queryForObject("select full_price from proposals where id = ?", Integer.class,
                proposalId);
        Map<Integer, LocalDate> dates = new LinkedHashMap<>();
        Map<Integer, List<DraftContent.Item>> items = new LinkedHashMap<>();
        jdbcTemplate.query("""
                select day_no, visit_date, sort_order, kakao_place_id, name, category, address_name, longitude,
                    latitude, place_url, visit_time, note, blind, owner_recommended, price, hint
                from proposal_slots where proposal_id = ? order by day_no, sort_order
                """, rs -> {
            int day = rs.getInt("day_no");
            dates.putIfAbsent(day, rs.getObject("visit_date", LocalDate.class));
            DraftContent.Place place = new DraftContent.Place(rs.getString("kakao_place_id"), rs.getString("name"),
                    PlaceCategory.valueOf(rs.getString("category")), null, rs.getString("address_name"), null,
                    rs.getBigDecimal("longitude"), rs.getBigDecimal("latitude"), rs.getString("place_url"));
            items.computeIfAbsent(day, d -> new ArrayList<>()).add(new DraftContent.Item(
                    "seed-" + day + "-" + rs.getInt("sort_order"), SlotSource.KAKAO_DIRECT, null, place, Set.of(),
                    false, null, rs.getString("visit_time"), null, rs.getString("note"), rs.getBoolean("blind"),
                    rs.getBoolean("owner_recommended"), rs.getInt("price"), rs.getString("hint"), ""));
        }, proposalId);
        List<DraftContent.Day> days = dates.entrySet().stream()
                .map(e -> new DraftContent.Day(e.getKey(), e.getValue(), items.get(e.getKey())))
                .toList();
        jdbcTemplate.update("update proposals set draft_content = ? where id = ?",
                draftContentCodec.write(new DraftContent(fullPrice, days)), proposalId);
    }

    private void endTrip(long requestId, LocalDate end, int nights) {
        LocalDate start = end.minusDays(nights);
        jdbcTemplate.update("update trip_request_regions set start_date = ?, end_date = ? where trip_request_id = ?",
                start, end, requestId);
        jdbcTemplate.update("""
                update trip_requests set start_date = ?, end_date = ?, status = 'TRAVELED' where id = ?
                """, start, end, requestId);
        for (int day = 1; day <= nights + 1; day++) {
            jdbcTemplate.update("""
                    update proposal_slots set visit_date = ?
                    where day_no = ? and proposal_id in (select id from proposals where trip_request_id = ?)
                    """, start.plusDays(day - 1L), day, requestId);
        }
        jdbcTemplate.queryForList("select id from proposals where trip_request_id = ?", Long.class, requestId)
                .forEach(this::writeDraft);
    }

    private int reviewAll(Random random, long accountId, List<Long> proposalIds) {
        int written = 0;
        for (long proposalId : proposalIds) {
            Long paid = jdbcTemplate.queryForObject(
                    "select count(*) from unlocks u join guest_profiles g on g.id = u.guest_profile_id "
                            + "where g.account_id = ? and u.proposal_id = ? and u.price_snapshot > 0",
                    Long.class, accountId, proposalId);
            if (paid == null || paid == 0 || random.nextInt(4) == 0) {
                continue;
            }
            reviewService.write(accountId, proposalId, new ReviewRequest(50 + random.nextInt(11) * 5,
                    random.nextBoolean() ? "현지 추천대로 다녔는데 좋았어요." : ""));
            written++;
        }
        return written;
    }

    private static BigDecimal jitter(Random random, BigDecimal base) {
        return base.add(BigDecimal.valueOf(random.nextDouble() * 0.05)).setScale(8, RoundingMode.HALF_UP);
    }

    private static String hint(String category) {
        return switch (category) {
            case "RESTAURANT" -> "현지인이 줄 서는 밥집";
            case "CAFE" -> "창가 자리가 좋은 카페";
            case "ACCOMMODATION" -> "조용한 숙소";
            case "ACTIVITY" -> "예약하면 좋은 체험";
            case "SHOPPING" -> "선물 사기 좋은 곳";
            default -> "사진 찍기 좋은 곳";
        };
    }

    private static List<String> pick(Random random, List<String> values, int count) {
        List<String> copy = new ArrayList<>(values);
        Collections.shuffle(copy, random);
        return List.copyOf(copy.subList(0, Math.min(count, copy.size())));
    }

    private static String two(int number) {
        return String.format("%02d", number);
    }
}
