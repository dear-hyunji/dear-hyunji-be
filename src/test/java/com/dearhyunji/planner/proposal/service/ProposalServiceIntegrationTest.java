package com.dearhyunji.planner.proposal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.idempotency.IdempotencyKey;
import com.dearhyunji.guest.proposal.service.UnlockService;
import com.dearhyunji.guest.myplan.service.port.MyPlanSlot;
import com.dearhyunji.guest.proposal.service.port.ProposalCard;
import com.dearhyunji.guest.proposal.service.port.ProposalSlotPrices;
import com.dearhyunji.guest.proposal.service.port.ProposalSlotPrices.BlindSlotPrice;
import com.dearhyunji.guest.wallet.domain.LedgerKind;
import com.dearhyunji.guest.wallet.service.WalletLedgerService;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.planner.library.client.KakaoPlaceSnapshot;
import com.dearhyunji.planner.library.domain.ClosedDay;
import com.dearhyunji.planner.library.dto.OpeningHoursValue;
import com.dearhyunji.planner.library.domain.OpeningHours;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.library.service.PlaceLibraryCommandService;
import com.dearhyunji.planner.library.service.PlaceLibrarySnapshot;
import com.dearhyunji.planner.library.service.PlaceRegistrationCommand;
import com.dearhyunji.planner.library.service.PlaceUpdateCommand;
import com.dearhyunji.planner.library.token.PlaceTokenCodec;
import com.dearhyunji.planner.profile.service.PlannerProfileService;
import com.dearhyunji.planner.proposal.domain.ProposalRead;
import com.dearhyunji.planner.proposal.dto.MyProposalRowResponse;
import com.dearhyunji.planner.proposal.dto.ProposalDetailResponse;
import com.dearhyunji.planner.proposal.dto.ProposalSummaryResponse;
import com.dearhyunji.planner.proposal.repository.ProposalReadRepository;
import com.dearhyunji.planner.proposal.service.ReceivedProposalQueryService.ProposalListSort;
import com.dearhyunji.planner.subscription.service.SubscriptionService;
import com.dearhyunji.planner.proposal.dto.ProposalDraftDto;
import com.dearhyunji.planner.proposal.dto.ProposalDraftDto.DraftDayDto;
import com.dearhyunji.planner.proposal.dto.ProposalDraftDto.DraftItemDto;
import com.dearhyunji.planner.proposal.dto.ValidationResultResponse;
import com.dearhyunji.planner.proposal.dto.ValidationResultResponse.ItemValidation;
import com.dearhyunji.planner.proposal.service.port.ProposalUnlockTarget;
import com.dearhyunji.planner.proposal.service.port.SlotPlace;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
class ProposalServiceIntegrationTest {

    static final BigDecimal LIBRARY_LONGITUDE = new BigDecimal("128.12345678");
    static final BigDecimal LIBRARY_LATITUDE = new BigDecimal("37.12345678");
    static final BigDecimal KAKAO_LONGITUDE = new BigDecimal("128.90000000");
    static final BigDecimal KAKAO_LATITUDE = new BigDecimal("37.75000000");

    @Autowired
    ProposalCommandService commandService;

    @Autowired
    ProposalQueryService queryService;

    @Autowired
    TripRequestCommandService tripRequestCommandService;

    @Autowired
    PlaceLibraryCommandService placeLibraryCommandService;

    @Autowired
    PlannerProfileService plannerProfileService;

    @Autowired
    PlaceTokenCodec placeTokenCodec;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    UnlockService unlockService;

    @Autowired
    WalletLedgerService walletLedgerService;

    @Autowired
    ProposalUnlockPortService unlockPorts;

    @Autowired
    ProposalBlindSlotAdapter blindSlots;

    @Autowired
    ProposalSlotPriceAdapter slotPrices;

    @Autowired
    ProposalCardAdapter proposalCards;

    @Autowired
    MyPlanSlotAdapter myPlanSlots;

    @Autowired
    TransactionTemplate transactionTemplate;

    @Autowired
    ReceivedProposalQueryService receivedProposals;

    @Autowired
    ProposalReadRepository readRepository;

    @Autowired
    ReceivedProposalDetailService receivedDetails;

    @Autowired
    SubscriptionService subscriptionService;

    List<Long> zoneIds;
    LocalDate base;

    @BeforeEach
    void setUp() {
        zoneIds = jdbcTemplate.queryForList(
                "select id from regions where type = 'TRAVEL_ZONE' and active = true order by id limit 2", Long.class);
        base = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(30);
    }

    @Test
    void 새_제안서는_내_권역_기간만큼_빈_Day를_돌려주고_저장하지_않는다() {
        long plannerId = planner();
        long requestId = request();

        ProposalDraftDto draft = commandService.getDraft(plannerId, requestId);

        assertThat(draft.id()).isNull();
        assertThat(draft.locked()).isFalse();
        assertThat(draft.days()).extracting(DraftDayDto::date)
                .containsExactly(base.toString(), base.plusDays(1).toString(), base.plusDays(2).toString());
        assertThat(count("select count(*) from proposals where planner_id = ?", plannerId)).isZero();
    }

    @Test
    void 임시저장은_장소를_서버가_채우고_KAKAO_DIRECT는_토큰_없이_다시_저장해도_snapshot을_유지한다() {
        long plannerId = planner();
        long requestId = request();
        long libraryPlaceId = libraryPlace(plannerId, "library-cafe", Set.of(ClosedDay.MONDAY), true);
        String token = placeTokenCodec.issue(kakaoPlace("direct-1"));

        ProposalDraftDto saved = commandService.saveDraft(plannerId, requestId, draft(requestId, 0,
                List.of(library("a", libraryPlaceId, false, 0)),
                List.of(direct("b", token, null, true, List.of("SUNDAY"))),
                List.of()));

        assertThat(saved.id()).isNotNull();
        DraftItemDto libraryItem = saved.days().get(0).items().getFirst();
        assertThat(libraryItem.name()).isEqualTo("장소함 카페");
        assertThat(libraryItem.category()).isEqualTo("카페");
        assertThat(libraryItem.closedDays()).containsExactly("MONDAY");
        assertThat(libraryItem.operatingInfoConfirmed()).isTrue();
        DraftItemDto directItem = saved.days().get(1).items().getFirst();
        assertThat(directItem.kakaoId()).isEqualTo("direct-1");
        assertThat(directItem.placeToken()).isNull();
        // 작성 화면 지도용 좌표: 장소함 칸·지도에서 바로 넣은 칸 모두 저장한 장소 좌표가 온다.
        assertThat(libraryItem.latitude()).isEqualByComparingTo(LIBRARY_LATITUDE);
        assertThat(libraryItem.longitude()).isEqualByComparingTo(LIBRARY_LONGITUDE);
        assertThat(directItem.latitude()).isEqualByComparingTo(KAKAO_LATITUDE);
        assertThat(directItem.longitude()).isEqualByComparingTo(KAKAO_LONGITUDE);

        ProposalDraftDto again = commandService.saveDraft(plannerId, requestId, draft(requestId, 0,
                List.of(library("a", libraryPlaceId, false, 0)),
                List.of(direct("b", null, "direct-1", true, List.of("SUNDAY"))),
                List.of()));
        assertThat(again.id()).isEqualTo(saved.id());
        assertThat(again.days().get(1).items().getFirst().name()).isEqualTo("카카오 식당");

        assertThat(commandService.getDraft(plannerId, requestId).days().get(1).items()).hasSize(1);
        assertThat(queryService.myProposals(plannerId)).isEmpty();
    }

    @Test
    void 지도에서_바로_넣은_칸도_영업_시간을_적고_빼고_다시_저장하면_유지하며_시간_밖이면_검증에서_막는다() {
        long plannerId = planner();
        long requestId = request();
        long libraryPlaceId = libraryPlace(plannerId, "hours-lib", Set.of(), true);
        ClosedDay day2 = ClosedDay.valueOf(base.plusDays(1).getDayOfWeek().name());
        ClosedDay closed = ClosedDay.valueOf(base.plusDays(5).getDayOfWeek().name());
        String token = placeTokenCodec.issue(kakaoPlace("direct-hours"));
        List<OpeningHoursValue> hours = List.of(new OpeningHoursValue(day2.name(), "10:00", "17:00"),
                new OpeningHoursValue(closed.name(), "10:00", "17:00"));

        // 쉬는 요일의 시간은 버린다. 칸 시각 18:30은 그날 영업 시간(10:00~17:00) 밖이다.
        ProposalDraftDto saved = commandService.saveDraft(plannerId, requestId, draft(requestId, 0,
                List.of(library("a", libraryPlaceId, false, 0)),
                List.of(withHours(direct("b", token, null, true, List.of(closed.name())), hours)),
                List.of(library("c", libraryPlaceId, false, 0))));
        assertThat(saved.days().get(1).items().getFirst().openingHours())
                .containsExactly(new OpeningHoursValue(day2.name(), "10:00", "17:00"));

        // 영업 시간을 모르는 화면처럼 빼고(null) 다시 저장해도 지우지 않는다.
        ProposalDraftDto kept = draft(requestId, 0,
                List.of(library("a", libraryPlaceId, false, 0)),
                List.of(direct("b", null, "direct-hours", true, List.of(closed.name()))),
                List.of(library("c", libraryPlaceId, false, 0)));
        assertThat(commandService.saveDraft(plannerId, requestId, kept).days().get(1).items().getFirst()
                .openingHours()).hasSize(1);

        ValidationResultResponse result = commandService.validate(plannerId, kept);
        assertThat(result.items()).filteredOn(item -> item.itemId().equals("b"))
                .extracting(ItemValidation::message)
                .containsExactly("위반 · 영업 시간 밖(" + weekdayLabel(day2) + " 10:00~17:00)");

        // 운영 정보를 확인하지 않았으면 영업 시간을 받지 않는다.
        expectCode(() -> commandService.saveDraft(plannerId, requestId, draft(requestId, 0,
                List.of(library("a", libraryPlaceId, false, 0)),
                List.of(withHours(direct("b", null, "direct-hours", false, List.of()), hours.subList(0, 1))),
                List.of())), "INVALID_OPENING_HOURS");
    }

    static DraftItemDto withHours(DraftItemDto item, List<OpeningHoursValue> hours) {
        return new DraftItemDto(item.id(), item.source(), item.placeId(), item.placeToken(), item.kakaoId(),
                item.name(), item.category(), item.time(), item.meal(), item.memo(), item.blind(),
                item.ownerRecommended(), item.price(), item.hint(), item.response(), item.closedDays(),
                item.operatingInfoConfirmed(), hours);
    }

    @Test
    void KAKAO_DIRECT는_토큰도_이전_snapshot도_없으면_MAP_PLACE_REQUIRED() {
        long plannerId = planner();
        long requestId = request();

        expectCode(() -> commandService.saveDraft(plannerId, requestId, draft(requestId, 0,
                List.of(direct("x", null, "unknown", false, List.of())), List.of(), List.of())),
                "MAP_PLACE_REQUIRED");
        expectCode(() -> commandService.saveDraft(plannerId, requestId, draft(requestId, 0,
                List.of(direct("x", placeTokenCodec.issue(kakaoPlace("d")), null, false, List.of("MONDAY"))),
                List.of(), List.of())),
                "INVALID_CLOSED_DAYS");
    }

    @Test
    void 남의_장소함_장소나_바뀐_일정은_저장되지_않는다() {
        long plannerId = planner();
        long otherPlannerId = planner();
        long requestId = request();
        long othersPlace = libraryPlace(otherPlannerId, "others", Set.of(), false);

        expectCode(() -> commandService.saveDraft(plannerId, requestId, draft(requestId, 0,
                List.of(library("a", othersPlace, false, 0)), List.of(), List.of())),
                "LIBRARY_PLACE_NOT_FOUND");
        ProposalDraftDto twoDays = new ProposalDraftDto(null, String.valueOf(requestId), List.of(
                new DraftDayDto(1, base.toString(), List.of()),
                new DraftDayDto(2, base.plusDays(1).toString(), List.of())), 0, false);
        expectCode(() -> commandService.saveDraft(plannerId, requestId, twoDays), "INVALID_PROPOSAL_DRAFT");
    }

    @Test
    void 내_제안서_목록의_열람_수는_실제로_연_여행자_수다() {
        long plannerId = planner();
        String guestProviderId = "proposal-guest-" + UUID.randomUUID();
        long guestAccountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, guestProviderId);
        long guestProfileId = guestFixture.guestProfile(guestProviderId);
        walletLedgerService.credit(guestProfileId, LedgerKind.CHARGE, 50, null);
        long openedRequest = tripRequestCommandService.create(guestAccountId, input());
        long untouchedRequest = request();
        long placeId = libraryPlace(plannerId, "count-place", Set.of(), true);
        long opened = commandService.submit(plannerId, fullDraft(openedRequest, placeId, 5));
        long untouched = commandService.submit(plannerId, fullDraft(untouchedRequest, placeId, 5));

        unlockService.unlockAll(guestAccountId, IdempotencyKey.from("count-" + UUID.randomUUID()), opened);

        assertThat(queryService.myProposals(plannerId))
                .extracting(MyProposalRowResponse::proposalId, MyProposalRowResponse::unlockCount)
                .containsExactlyInAnyOrder(tuple(String.valueOf(opened), 1), tuple(String.valueOf(untouched), 0));
    }

    @Test
    void 받은_제안서_목록은_현지력순_최신순으로_정렬하고_남은_전체가와_안_읽음을_알려준다() {
        String guestProviderId = "proposal-guest-" + UUID.randomUUID();
        long guestAccountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, guestProviderId);
        long guestProfileId = guestFixture.guestProfile(guestProviderId);
        walletLedgerService.credit(guestProfileId, LedgerKind.CHARGE, 50, null);
        long requestId = tripRequestCommandService.create(guestAccountId, input());

        long trialAccountId = accountLinkService.findOrCreateAccount(
                AuthProvider.GOOGLE, "proposal-planner-" + UUID.randomUUID());
        long older = plannerProfileService.onboard(trialAccountId, zoneIds.get(0)).plannerId();
        subscriptionService.startTrial(older, trialAccountId);
        long newer = planner();
        long drafter = planner();
        long olderPlace = libraryPlace(older, "list-older", Set.of(), true);
        long newerPlace = libraryPlace(newer, "list-newer", Set.of(), true);
        long olderProposal = commandService.submit(older, fullDraft(requestId, olderPlace, 3));
        long newerProposal = commandService.submit(newer, draft(requestId, 4,
                List.of(library("a", newerPlace, true, 2)), List.of(library("b", newerPlace, true, 3)),
                List.of(library("c", newerPlace, false, 0))));
        commandService.saveDraft(drafter, requestId, draft(requestId, 0, List.of(), List.of(), List.of()));

        // 먼저 제출한 현지가 100점 후기 1개로 현지력 58, 나중에 제출한 현지는 후기가 없어 50이다.
        jdbcTemplate.update("""
                insert into reviews (guest_profile_id, proposal_id, planner_id, trip_request_id, score, text,
                                     score_month, created_at)
                values (?, ?, ?, ?, 100, '', ?, ?)
                """, guestProfileId, olderProposal, older, requestId, base.withDayOfMonth(1), base.atStartOfDay());
        long newerFirstSlot = jdbcTemplate.queryForObject(
                "select min(id) from proposal_slots where proposal_id = ? and blind = true", Long.class, newerProposal);
        unlockService.unlockSlot(guestAccountId, IdempotencyKey.from("list-" + UUID.randomUUID()), newerProposal,
                newerFirstSlot);

        List<ProposalSummaryResponse> byScore = receivedProposals.list(guestAccountId, requestId,
                ProposalListSort.SCORE);
        assertThat(byScore).extracting(ProposalSummaryResponse::id)
                .containsExactly(String.valueOf(olderProposal), String.valueOf(newerProposal));
        ProposalSummaryResponse olderRow = byScore.get(0);
        assertThat(olderRow.plannerLabel()).endsWith(" 현지");
        assertThat(olderRow.premium()).isTrue();
        assertThat(olderRow.localScore()).isEqualTo(58);
        assertThat(olderRow.ratingCount()).isEqualTo(1);
        assertThat(olderRow.placeCount()).isEqualTo(3);
        assertThat(olderRow.blindSlotCount()).isEqualTo(1);
        assertThat(olderRow.passCount()).isZero();
        assertThat(olderRow.checkCount()).isEqualTo(3);
        assertThat(olderRow.fullPriceNow()).isEqualTo(3);
        assertThat(olderRow.unread()).isTrue();

        // 칸 하나(2도장)를 연 제안서는 남은 전체가가 4 - 2 = 2이고 안 읽음이 아니다.
        ProposalSummaryResponse newerRow = byScore.get(1);
        assertThat(newerRow.premium()).isFalse();
        assertThat(newerRow.localScore()).isEqualTo(50);
        assertThat(newerRow.ratingCount()).isZero();
        assertThat(newerRow.blindSlotCount()).isEqualTo(2);
        assertThat(newerRow.fullPriceNow()).isEqualTo(2);
        assertThat(newerRow.unread()).isFalse();

        assertThat(receivedProposals.list(guestAccountId, requestId, ProposalListSort.LATEST))
                .extracting(ProposalSummaryResponse::id)
                .containsExactly(String.valueOf(newerProposal), String.valueOf(olderProposal));

        // 상세를 열어 본 기록이 있으면 안 읽음이 아니다.
        readRepository.saveAndFlush(ProposalRead.of(guestProfileId, olderProposal, base.atStartOfDay()));
        assertThat(receivedProposals.list(guestAccountId, requestId, ProposalListSort.SCORE))
                .extracting(ProposalSummaryResponse::unread)
                .containsExactly(false, false);
        assertThat(jdbcTemplate.queryForList("select distinct badge_kind from proposal_slots where proposal_id = ?",
                String.class, olderProposal)).containsExactly("CHECK");
        assertThat(jdbcTemplate.queryForList("select distinct ai_unchecked from proposal_slots where proposal_id = ?",
                Boolean.class, olderProposal)).containsExactly(true);
    }

    @Test
    void 맞춤순은_요청_반영도_다음에_현지력_프리미엄_순이고_점수_없는_옛_제안서는_처음_볼_때_채운다() {
        String guestProviderId = "fit-guest-" + UUID.randomUUID();
        long guestAccountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, guestProviderId);
        long guestProfileId = guestFixture.guestProfile(guestProviderId);
        long requestId = tripRequestCommandService.create(guestAccountId, input());

        // 목적은 힐링·먹거리. 카페는 두 목적에 다 맞아 코드 점수 60 + AI 없음 20 → 80점, 쇼핑만 둔 제안서는 30 + 20 → 50점.
        long reviewed = planner();
        long premium = trialPlanner();
        long plain = planner();
        long premiumOffTopic = trialPlanner();
        long reviewedProposal = commandService.submit(reviewed,
                fullDraft(requestId, libraryPlace(reviewed, "fit-a", Set.of(), true), 0));
        long premiumProposal = commandService.submit(premium,
                fullDraft(requestId, libraryPlace(premium, "fit-b", Set.of(), true), 0));
        long plainProposal = commandService.submit(plain,
                fullDraft(requestId, libraryPlace(plain, "fit-c", Set.of(), true), 0));
        long offTopicProposal = commandService.submit(premiumOffTopic,
                fullDraft(requestId, libraryPlace(premiumOffTopic, "fit-d", PlaceCategory.SHOPPING), 0));
        // 후기 100점 하나로 현지력 58. 나머지는 50.
        jdbcTemplate.update("""
                insert into reviews (guest_profile_id, proposal_id, planner_id, trip_request_id, score, text,
                                     score_month, created_at)
                values (?, ?, ?, ?, 100, '', ?, ?)
                """, guestProfileId, reviewedProposal, reviewed, requestId, base.withDayOfMonth(1),
                base.atStartOfDay());
        // 이 컬럼 전에 제출한 제안서처럼 점수를 비운다.
        jdbcTemplate.update("update proposals set fit_score = null where id = ?", plainProposal);

        List<ProposalSummaryResponse> byFit = receivedProposals.list(guestAccountId, requestId,
                ProposalListSort.from(null));

        // 요청 반영도가 같으면 현지력 높은 순, 현지력도 같으면 프리미엄이 먼저. 반영도가 낮으면 프리미엄이어도 뒤다.
        assertThat(byFit).extracting(ProposalSummaryResponse::id).containsExactly(
                String.valueOf(reviewedProposal), String.valueOf(premiumProposal), String.valueOf(plainProposal),
                String.valueOf(offTopicProposal));
        assertThat(byFit).extracting(ProposalSummaryResponse::fitScore).containsExactly(80, 80, 80, 50);
        assertThat(byFit).extracting(ProposalSummaryResponse::fitGrade).containsExactly(8, 8, 8, 5);
        assertThat(jdbcTemplate.queryForObject("select fit_score from proposals where id = ?", Integer.class,
                plainProposal)).isEqualTo(80);
        assertThat(jdbcTemplate.queryForObject("select fit_score from proposals where id = ?", Integer.class,
                offTopicProposal)).isEqualTo(50);
        // 현지력순은 그대로 현지력이 먼저다.
        assertThat(receivedProposals.list(guestAccountId, requestId, ProposalListSort.SCORE).getFirst().id())
                .isEqualTo(String.valueOf(reviewedProposal));
    }

    @Test
    void 받은_제안서_상세는_연_칸만_장소를_보여주고_처음_열면_읽음을_남긴다() {
        String guestProviderId = "proposal-guest-" + UUID.randomUUID();
        long guestAccountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, guestProviderId);
        long guestProfileId = guestFixture.guestProfile(guestProviderId);
        walletLedgerService.credit(guestProfileId, LedgerKind.CHARGE, 50, null);
        long requestId = tripRequestCommandService.create(guestAccountId, input());
        long plannerId = planner();
        long near = libraryPlace(plannerId, "detail-near", Set.of(), true);
        long far = placeLibraryCommandService.register(plannerId, new PlaceRegistrationCommand(
                "detail-far-" + UUID.randomUUID(), "먼 식당", PlaceCategory.RESTAURANT, "음식점 > 한식",
                null, "강원특별자치도 강릉시 경포로 1", null,
                new BigDecimal("128.22345678"), new BigDecimal("37.22345678"),
                "https://place.map.kakao.com/456", "", Set.of(), true)).id();
        jdbcTemplate.update("update place_library_items set verification_status = 'PUBLIC_DATA_VERIFIED' where id = ?",
                far);
        long proposalId = commandService.submit(plannerId, draft(requestId, 4,
                List.of(library("a", far, true, 2), library("a2", near, false, 0)),
                List.of(library("b", near, true, 3)),
                List.of(library("c", near, false, 0))));
        // verification은 제출 때 값이라, 제출 뒤 장소함이 바뀌어도 상세는 그대로다.
        jdbcTemplate.update("update place_library_items set verification_status = 'KAKAO_ONLY' where id = ?", far);
        jdbcTemplate.update("update place_library_items set verification_status = 'PUBLIC_DATA_VERIFIED' where id = ?",
                near);

        // 목록만 봐서는 읽음이 남지 않는다(봉한 카드의 동선 미리보기).
        ProposalSummaryResponse card = receivedProposals.list(guestAccountId, requestId, ProposalListSort.LATEST)
                .getFirst();
        assertThat(card.unread()).isTrue();
        assertThat(count("select count(*) from proposal_reads where guest_profile_id = ? and proposal_id = ?",
                guestProfileId, proposalId)).isZero();

        ProposalDetailResponse before = receivedDetails.detail(guestAccountId, proposalId);
        // 동선 미리보기는 상세 mapPos와 같은 규칙·같은 값이다(잠긴 칸은 대략 위치).
        assertThat(card.routePreview()).isEqualTo(routeOf(before));
        assertThat(card.routePreview().getFirst().points())
                .containsExactly(new ProposalSummaryResponse.RoutePoint(90, 10, false),
                        new ProposalSummaryResponse.RoutePoint(10, 90, true));

        assertThat(before.requestId()).isEqualTo(String.valueOf(requestId));
        assertThat(before.plannerLabel()).endsWith(" 현지");
        assertThat(before.review()).isNull();
        assertThat(before.fullPriceOriginal()).isEqualTo(4);
        assertThat(before.fullPriceNow()).isEqualTo(4);
        assertThat(before.lockedCount()).isEqualTo(2);
        assertThat(before.days()).extracting(ProposalDetailResponse.Day::day).containsExactly(1, 2, 3);
        ProposalDetailResponse.Day day1 = before.days().getFirst();
        assertThat(day1.date()).isEqualTo(base.toString());
        // 잠긴 칸이 끼는 이동은 거리로 위치를 좁힐 수 있어 숨긴다.
        // 잠긴 칸이 끼는 이동은 거리·수단 없이 5분 단위 시간만 보인다.
        assertThat(day1.legs()).containsExactly("이동 약 40분");
        ProposalDetailResponse.Slot locked = day1.slots().get(0);
        assertThat(locked.order()).isEqualTo(1);
        assertThat(locked.unlocked()).isFalse();
        assertThat(locked.place()).isNull();
        assertThat(locked.hint()).isEqualTo("바다 보이는 곳");
        assertThat(locked.price()).isEqualTo(2);
        assertThat(locked.category()).isEqualTo("식당");
        assertThat(locked.badge().kind()).isEqualTo("CHECK");
        assertThat(locked.badge().source()).isEqualTo("AI");
        // 배지 출처와 따로, 잠긴 칸도 영업신고(공공데이터) 확인 여부를 내려 준다.
        assertThat(locked.verification()).isEqualTo("PUBLIC_DATA_VERIFIED");
        assertThat(locked.mapPos().x() % 10).isZero();
        assertThat(locked.mapPos().y() % 10).isZero();
        ProposalDetailResponse.Slot open = day1.slots().get(1);
        assertThat(open.unlocked()).isTrue();
        assertThat(open.hint()).isNull();
        assertThat(open.price()).isZero();
        assertThat(open.place().name()).isEqualTo("장소함 카페");
        assertThat(open.place().category()).isEqualTo("카페");
        assertThat(open.place().note()).isEqualTo("추천 문구");
        assertThat(open.verification()).isEqualTo("KAKAO_ONLY");
        // 먼 식당이 북동쪽(x 큼, y 작음), 장소함 카페가 남서쪽이다.
        assertThat(locked.mapPos()).isEqualTo(new ProposalDetailResponse.MapPos(90, 10));
        assertThat(open.mapPos()).isEqualTo(new ProposalDetailResponse.MapPos(10, 90));

        // 처음 열면 읽음을 남기고, 다시 열어도 한 줄이다.
        receivedDetails.detail(guestAccountId, proposalId);
        assertThat(count("select count(*) from proposal_reads where guest_profile_id = ? and proposal_id = ?",
                guestProfileId, proposalId)).isOne();

        // 칸 하나(2도장)를 열면 그 칸 장소가 보이고, 남은 칸은 min(3, 남은 전체가 2) = 2도장이다.
        unlockService.unlockSlot(guestAccountId, IdempotencyKey.from("detail-" + UUID.randomUUID()), proposalId,
                Long.parseLong(locked.id()));
        ProposalDetailResponse after = receivedDetails.detail(guestAccountId, proposalId);
        assertThat(receivedProposals.list(guestAccountId, requestId, ProposalListSort.LATEST).getFirst()
                .routePreview()).isEqualTo(routeOf(after));
        assertThat(after.fullPriceNow()).isEqualTo(2);
        assertThat(after.lockedCount()).isEqualTo(1);
        ProposalDetailResponse.Slot opened = after.days().get(0).slots().get(0);
        assertThat(opened.unlocked()).isTrue();
        assertThat(opened.price()).isZero();
        assertThat(opened.place().name()).isEqualTo("먼 식당");
        assertThat(opened.hint()).isEqualTo("바다 보이는 곳");
        assertThat(after.days().get(0).legs()).singleElement().asString().contains("·");
        assertThat(after.days().get(1).slots().getFirst().price()).isEqualTo(2);

        // 이 현지가 받은 가장 최근 글 후기를 연락처를 가려 보여 준다.
        jdbcTemplate.update("""
                insert into reviews (guest_profile_id, proposal_id, planner_id, trip_request_id, score, text,
                                     score_month, created_at)
                values (?, ?, ?, ?, 100, ?, ?, ?)
                """, guestProfileId, proposalId, plannerId, requestId, "좋았어요 010-1234-5678",
                base.withDayOfMonth(1), base.atStartOfDay());
        String nickname = jdbcTemplate.queryForObject("select nickname from guest_profiles where id = ?",
                String.class, guestProfileId);
        assertThat(receivedDetails.detail(guestAccountId, proposalId).review())
                .isEqualTo(new ProposalDetailResponse.Review("좋았어요 [연락처]",
                        nickname + " · 3인 · " + base.getMonthValue() + "월 여행"));
    }

    @Test
    void 받은_제안서_상세는_의뢰서_주인만_보고_임시저장은_404() {
        long plannerId = planner();
        String ownerProviderId = "proposal-guest-" + UUID.randomUUID();
        long ownerAccountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, ownerProviderId);
        guestFixture.guestProfile(ownerProviderId);
        long requestId = tripRequestCommandService.create(ownerAccountId, input());
        long placeId = libraryPlace(plannerId, "detail-owner", Set.of(), true);
        long submitted = commandService.submit(plannerId, fullDraft(requestId, placeId, 3));
        long draftOnly = Long.parseLong(commandService.saveDraft(planner(), requestId,
                draft(requestId, 0, List.of(), List.of(), List.of())).id());
        String otherProviderId = "proposal-guest-" + UUID.randomUUID();
        long otherAccountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, otherProviderId);
        guestFixture.guestProfile(otherProviderId);

        expectCode(() -> receivedDetails.detail(otherAccountId, submitted), "FORBIDDEN");
        expectCode(() -> receivedDetails.detail(ownerAccountId, draftOnly), "NOT_FOUND");
        expectCode(() -> receivedDetails.detail(ownerAccountId, 999_999_999L), "NOT_FOUND");
        assertThat(count("select count(*) from proposal_reads where proposal_id = ?", submitted)).isZero();
    }

    @Test
    void 받은_제안서_목록은_의뢰서_주인만_본다() {
        long requestId = request();
        String otherProviderId = "proposal-guest-" + UUID.randomUUID();
        long otherAccountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, otherProviderId);
        guestFixture.guestProfile(otherProviderId);
        long noProfileAccountId = accountLinkService.findOrCreateAccount(
                AuthProvider.GOOGLE, "proposal-guest-" + UUID.randomUUID());

        expectCode(() -> receivedProposals.list(otherAccountId, requestId, ProposalListSort.SCORE), "FORBIDDEN");
        expectCode(() -> receivedProposals.list(otherAccountId, 999_999_999L, ProposalListSort.SCORE), "NOT_FOUND");
        expectCode(() -> receivedProposals.list(noProfileAccountId, requestId, ProposalListSort.SCORE),
                "SETUP_REQUIRED");
        expectCode(() -> ProposalListSort.from("views"), "BAD_REQUEST");
        assertThat(ProposalListSort.from(null)).isEqualTo(ProposalListSort.FIT);
        assertThat(ProposalListSort.from("fit")).isEqualTo(ProposalListSort.FIT);
    }

    @Test
    void 제출은_빈_Day나_전체_가격_초과를_422로_막고_통과하면_칸을_snapshot으로_저장한다() {
        long plannerId = planner();
        long requestId = request();
        long placeId = libraryPlace(plannerId, "submit-place", Set.of(), true);

        expectCode(() -> commandService.submit(plannerId, draft(requestId, 0,
                List.of(library("a", placeId, false, 0)), List.of(), List.of())), "VALIDATION_FAILED");
        expectCode(() -> commandService.submit(plannerId, fullDraft(requestId, placeId, 11)),
                "INVALID_PROPOSAL_DRAFT");

        long proposalId = commandService.submit(plannerId, fullDraft(requestId, placeId, 5));

        assertThat(status(proposalId)).isEqualTo("SUBMITTED");
        assertThat(count("select count(*) from proposal_slots where proposal_id = ?", proposalId)).isEqualTo(3);
        assertThat(count("select count(*) from proposal_slots where proposal_id = ? and blind = true and price = 5",
                proposalId)).isOne();
        List<MyProposalRowResponse> rows = queryService.myProposals(plannerId);
        assertThat(rows).singleElement().satisfies(row -> {
            assertThat(row.proposalId()).isEqualTo(String.valueOf(proposalId));
            assertThat(row.editState()).isEqualTo("EDITABLE");
            assertThat(row.requestStatus()).isEqualTo("모집 중");
            assertThat(row.people()).isEqualTo("여성 2명 · 남성 1명");
        });

        // 다시 임시저장해도 제출본(칸 행)은 그대로, 다시 제출하면 같은 제안서의 칸을 바꾼다.
        commandService.saveDraft(plannerId, requestId, draft(requestId, 0,
                List.of(library("a", placeId, false, 0)), List.of(), List.of()));
        assertThat(count("select count(*) from proposal_slots where proposal_id = ?", proposalId)).isEqualTo(3);
        long resubmitted = commandService.submit(plannerId, fullDraft(requestId, placeId, 0));
        assertThat(resubmitted).isEqualTo(proposalId);
        assertThat(count("select count(*) from proposal_slots where proposal_id = ? and blind = true", proposalId))
                .isZero();
    }

    @Test
    void 검증은_앞_칸에서_오는_이동_시간이_모자라거나_같은_시각이거나_바로_앞_칸과_같은_장소면_위반이다() {
        long plannerId = planner();
        long requestId = request();
        long here = libraryPlace(plannerId, "move-here", Set.of(), true);
        // 직선 약 14km(우회 계수 1.3 → 약 18km), 자차 약 40분
        long there = placeLibraryCommandService.register(plannerId, new PlaceRegistrationCommand(
                "move-there-" + UUID.randomUUID(), "먼 식당", PlaceCategory.RESTAURANT, "음식점 > 한식",
                null, "강원특별자치도 강릉시 경포로 1", null,
                new BigDecimal("128.22345678"), new BigDecimal("37.22345678"),
                "https://place.map.kakao.com/456", "", Set.of(), true)).id();

        ValidationResultResponse result = commandService.validate(plannerId, draft(requestId, 0,
                List.of(library("a", here, false, 0), at(library("short", there, false, 0), "10:30")),
                List.of(at(library("b", here, false, 0), "09:00"), at(library("same-time", there, false, 0), "09:00")),
                List.of(library("c", here, false, 0), at(library("ok", there, false, 0), "11:00"),
                        at(library("dup", there, false, 0), "15:00"))));

        assertThat(result.canSubmit()).isFalse();
        assertThat(result.items()).extracting(ItemValidation::itemId, ItemValidation::kind, ItemValidation::message)
                .containsExactly(
                        tuple("a", "CHECK", "AI 요청사항 미검증 · 운영 정보 확인"),
                        tuple("short", "VIOLATION", "위반 · 이동 시간 부족(앞 칸에서 약 40분, 30분 뒤 시작)"),
                        tuple("b", "CHECK", "AI 요청사항 미검증 · 운영 정보 확인"),
                        tuple("same-time", "VIOLATION", "위반 · 앞 칸과 같은 시각"),
                        tuple("c", "CHECK", "AI 요청사항 미검증 · 운영 정보 확인"),
                        tuple("ok", "CHECK", "AI 요청사항 미검증 · 운영 정보 확인"),
                        tuple("dup", "VIOLATION", "위반 · 바로 앞 칸과 같은 장소"));
        expectCode(() -> commandService.submit(plannerId, draft(requestId, 0,
                List.of(library("a", here, false, 0), at(library("short", there, false, 0), "10:30")),
                List.of(library("b", here, false, 0)), List.of(library("c", here, false, 0)))), "VALIDATION_FAILED");
    }

    @Test
    void 같은_장소는_하루_3번까지_떨어뜨려_두면_통과하고_4번째부터_위반이다() {
        long plannerId = planner();
        long requestId = request();
        long beach = libraryPlace(plannerId, "repeat-beach", Set.of(), true);
        long cafe = libraryPlace(plannerId, "repeat-cafe", Set.of(), true);

        // 장소함 카페 두 곳은 좌표가 같아 이동 시간이 0분이다.
        ValidationResultResponse result = commandService.validate(plannerId, draft(requestId, 0,
                List.of(at(library("b1", beach, false, 0), "09:00"), at(library("c1", cafe, false, 0), "11:00"),
                        at(library("b2", beach, false, 0), "13:00"), at(library("c2", cafe, false, 0), "15:00"),
                        at(library("b3", beach, false, 0), "17:00"), at(library("c3", cafe, false, 0), "19:00"),
                        at(library("b4", beach, false, 0), "21:00")),
                List.of(library("d2", beach, false, 0)),
                List.of(library("d3", beach, false, 0))));

        assertThat(result.items()).filteredOn(item -> item.kind().equals("VIOLATION"))
                .extracting(ItemValidation::itemId, ItemValidation::message)
                .containsExactly(tuple("b4", "위반 · 같은 장소는 하루 3번까지"));

        long proposalId = commandService.submit(plannerId, draft(requestId, 0,
                List.of(at(library("b1", beach, false, 0), "09:00"), at(library("c1", cafe, false, 0), "11:00"),
                        at(library("b2", beach, false, 0), "13:00"), at(library("c2", cafe, false, 0), "15:00"),
                        at(library("b3", beach, false, 0), "17:00")),
                List.of(library("d2", beach, false, 0)),
                List.of(library("d3", beach, false, 0))));
        assertThat(count("select count(*) from proposal_slots where proposal_id = ? and day_no = 1", proposalId))
                .isEqualTo(5);
    }

    @Test
    void 전체_열기_가격이_가린_칸_합계보다_크면_합계로_맞추고_가린_칸이_없으면_제출할_때_0으로_맞춘다() {
        long plannerId = planner();
        long requestId = request();
        long placeId = libraryPlace(plannerId, "cap-place", Set.of(), true);

        ProposalDraftDto saved = commandService.saveDraft(plannerId, requestId, draft(requestId, 9,
                List.of(library("a", placeId, true, 5)), List.of(library("b", placeId, false, 0)),
                List.of(library("c", placeId, true, 2))));
        assertThat(saved.fullPrice()).isEqualTo(7);

        // 가린 칸을 고르기 전에 정한 가격은 임시저장으로 지우지 않는다.
        ProposalDraftDto noBlind = commandService.saveDraft(plannerId, requestId, fullDraftWithPrice(requestId, placeId, 3));
        assertThat(noBlind.fullPrice()).isEqualTo(3);

        long proposalId = commandService.submit(plannerId, fullDraftWithPrice(requestId, placeId, 3));
        assertThat(count("select full_price from proposals where id = ?", proposalId)).isZero();
    }

    ProposalDraftDto fullDraftWithPrice(long requestId, long placeId, int fullPrice) {
        return draft(requestId, fullPrice, List.of(library("a", placeId, false, 0)),
                List.of(library("b", placeId, false, 0)), List.of(library("c", placeId, false, 0)));
    }

    static DraftItemDto at(DraftItemDto item, String time) {
        return new DraftItemDto(item.id(), item.source(), item.placeId(), item.placeToken(), item.kakaoId(),
                item.name(), item.category(), time, item.meal(), item.memo(), item.blind(), item.ownerRecommended(),
                item.price(), item.hint(), item.response(), item.closedDays(), item.operatingInfoConfirmed(), item.openingHours());
    }

    @Test
    void 검증은_휴무_미확인_30일_초과_폐업_의심을_칸별_위반으로_돌려주고_제출도_같은_규칙으로_막는다() {
        long plannerId = planner();
        long requestId = request();
        ClosedDay day1 = ClosedDay.valueOf(base.getDayOfWeek().name());
        ClosedDay day3 = ClosedDay.valueOf(base.plusDays(2).getDayOfWeek().name());
        long ok = libraryPlace(plannerId, "v-ok", Set.of(), true);
        long closedOnDay1 = libraryPlace(plannerId, "v-closed", Set.of(day1), true);
        long unconfirmed = libraryPlace(plannerId, "v-unconfirmed", Set.of(), false);
        long stale = libraryPlace(plannerId, "v-stale", Set.of(), true);
        long suspect = libraryPlace(plannerId, "v-suspect", Set.of(), true);
        long verified = libraryPlace(plannerId, "v-verified", Set.of(), true);
        jdbcTemplate.update("update place_library_items set closed_days_checked_at = ? where id = ?",
                java.time.LocalDateTime.now(TimeConfig.BUSINESS_ZONE).minusDays(31), stale);
        jdbcTemplate.update("update place_library_items set status = 'SUSPECT_CLOSED' where id = ?", suspect);
        jdbcTemplate.update("update place_library_items set verification_status = 'PUBLIC_DATA_VERIFIED' where id = ?",
                verified);
        String token = placeTokenCodec.issue(kakaoPlace("v-direct"));
        ProposalDraftDto draft = draft(requestId, 0,
                List.of(library("ok", ok, false, 0), library("closed", closedOnDay1, false, 0),
                        library("unconfirmed", unconfirmed, false, 0)),
                List.of(library("stale", stale, false, 0)),
                List.of(library("suspect", suspect, false, 0), library("verified", verified, false, 0),
                        direct("direct", token, null, true, List.of(day3.name()))));

        ValidationResultResponse result = commandService.validate(plannerId, draft);

        assertThat(result.items()).extracting(ItemValidation::itemId, ItemValidation::kind, ItemValidation::source)
                .containsExactly(
                        tuple("ok", "CHECK", "AI"),
                        tuple("closed", "VIOLATION", "RULE"),
                        tuple("unconfirmed", "VIOLATION", "RULE"),
                        tuple("stale", "VIOLATION", "RULE"),
                        tuple("suspect", "VIOLATION", "PUBLIC_DATA"),
                        tuple("verified", "CHECK", "AI"),
                        tuple("direct", "VIOLATION", "RULE"));
        assertThat(result.items()).extracting(ItemValidation::message).containsExactly(
                "AI 요청사항 미검증 · 운영 정보 확인",
                "위반 · 정기 휴무(" + weekdayLabel(day1) + ")",
                "위반 · 운영 정보 미확인",
                "위반 · 운영 정보 확인 후 30일 지남",
                "위반 · 폐업 의심 장소",
                "AI 요청사항 미검증 · 운영 정보 확인",
                "위반 · 정기 휴무(" + weekdayLabel(day3) + ")");
        assertThat(result.steps().subList(0, 2))
                .extracting(ValidationResultResponse.Step::result, ValidationResultResponse.Step::kind)
                .containsExactly(tuple("위반 4", "VIOLATION"), tuple("위반 1", "VIOLATION"));
        // AI 미검증 안내가 있더라도 규칙 위반에 따른 제출 차단은 유지한다.
        assertThat(result.steps().get(2).kind()).isEqualTo("CHECK");
        assertThat(result.steps().get(2).unavailableReason()).isEqualTo("CHECK_FAILED");
        assertThat(result.steps().get(2).result()).contains("AI 요청사항 검증", "미검증 상태");
        assertThat(result.canSubmit()).isFalse();
        assertThat(result.problems()).containsExactly("위반 5건을 고쳐야 제출돼요.");
        assertThat(count("select count(*) from proposals where planner_id = ?", plannerId)).isZero();

        expectCode(() -> commandService.submit(plannerId, draft), "VALIDATION_FAILED");

        ValidationResultResponse clean = commandService.validate(plannerId, fullDraft(requestId, ok, 0));
        assertThat(clean.canSubmit()).isTrue();
        assertThat(clean.problems()).isEmpty();
        assertThat(clean.steps()).extracting(ValidationResultResponse.Step::kind).containsExactly("PASS", "PASS", "CHECK");
    }

    @Test
    void 장소함에_적은_영업_시간_밖에_잡은_칸은_검증과_제출에서_막는다() {
        long plannerId = planner();
        long requestId = request();
        ClosedDay day1 = ClosedDay.valueOf(base.getDayOfWeek().name());
        long placeId = libraryPlace(plannerId, "v-hours", Set.of(), true);
        PlaceLibrarySnapshot place = placeLibraryCommandService.update(plannerId, placeId, version(placeId),
                new PlaceUpdateCommand("", Set.of(), Map.of(day1, OpeningHours.of("11:00", "20:00")), true));
        assertThat(place.openingHours()).containsOnlyKeys(day1);

        // 둘째·셋째 날은 영업 시간을 적지 않은 요일이라 따지지 않는다.
        ProposalDraftDto early = draft(requestId, 0, List.of(library("early", placeId, false, 0)),
                List.of(library("b", placeId, false, 0)), List.of(library("c", placeId, false, 0)));
        ValidationResultResponse result = commandService.validate(plannerId, early);
        assertThat(result.items()).extracting(ItemValidation::itemId, ItemValidation::message).containsExactly(
                tuple("early", "위반 · 영업 시간 밖(" + weekdayLabel(day1) + " 11:00~20:00)"),
                tuple("b", "AI 요청사항 미검증 · 운영 정보 확인"),
                tuple("c", "AI 요청사항 미검증 · 운영 정보 확인"));
        assertThat(result.canSubmit()).isFalse();
        expectCode(() -> commandService.submit(plannerId, early), "VALIDATION_FAILED");

        ProposalDraftDto inHours = draft(requestId, 0, List.of(at(library("noon", placeId, false, 0), "12:00")),
                List.of(library("b", placeId, false, 0)), List.of(library("c", placeId, false, 0)));
        assertThat(commandService.validate(plannerId, inHours).canSubmit()).isTrue();
    }

    private long version(long placeId) {
        return count("select version from place_library_items where id = ?", placeId);
    }

    private static String weekdayLabel(ClosedDay day) {
        return String.valueOf("월화수목금토일".charAt(day.ordinal()));
    }

    @Test
    void 열람된_제안서는_임시저장도_제출도_PROPOSAL_LOCKED() {
        long plannerId = planner();
        long requestId = request();
        long placeId = libraryPlace(plannerId, "locked-place", Set.of(), true);
        long proposalId = commandService.submit(plannerId, fullDraft(requestId, placeId, 0));
        jdbcTemplate.update("update proposals set status = 'LOCKED' where id = ?", proposalId);

        expectCode(() -> commandService.saveDraft(plannerId, requestId, fullDraft(requestId, placeId, 0)),
                "PROPOSAL_LOCKED");
        expectCode(() -> commandService.submit(plannerId, fullDraft(requestId, placeId, 0)), "PROPOSAL_LOCKED");
        assertThat(commandService.getDraft(plannerId, requestId).locked()).isTrue();
        assertThat(queryService.myProposals(plannerId)).singleElement()
                .satisfies(row -> assertThat(row.editState()).isEqualTo("LOCKED_UNLOCKED"));
    }

    @Test
    void 마감된_의뢰서와_내_의뢰서에는_제안할_수_없다() {
        long plannerId = planner();
        long closedRequestId = request();
        jdbcTemplate.update("update trip_requests set status = 'CLOSED' where id = ?", closedRequestId);
        expectCode(() -> commandService.getDraft(plannerId, closedRequestId), "REQUEST_CLOSED");

        String providerId = "proposal-self-" + UUID.randomUUID();
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, providerId);
        guestFixture.guestProfile(providerId);
        long selfPlannerId = plannerProfileService.onboard(accountId, zoneIds.get(0)).plannerId();
        long ownRequestId = tripRequestCommandService.create(accountId, input());
        expectCode(() -> commandService.getDraft(selfPlannerId, ownRequestId), "SELF_PROPOSAL");
    }

    @Test
    void 의뢰서_수정은_임시저장을_새_날짜로_옮겨_안내를_붙이고_제출된_제안이_있으면_REQUEST_LOCKED() {
        long plannerId = planner();
        String guestProvider = "proposal-guest-" + UUID.randomUUID();
        long guestAccountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, guestProvider);
        guestFixture.guestProfile(guestProvider);
        long requestId = tripRequestCommandService.create(guestAccountId, input());
        long placeId = libraryPlace(plannerId, "revise-place", Set.of(), true);

        commandService.saveDraft(plannerId, requestId, draft(requestId, 0,
                List.of(library("a", placeId, false, 0)), List.of(), List.of()));
        // 권역·날짜가 그대로인 수정: 같은 작업본이 그대로 남고 안내도 없다.
        long draftId = count("select id from proposals where trip_request_id = ?", requestId);
        tripRequestCommandService.revise(guestAccountId, requestId, notesChangedInput());
        ProposalDraftDto same = commandService.getDraft(plannerId, requestId);
        assertThat(same.id()).isEqualTo(String.valueOf(draftId));
        assertThat(same.days()).extracting(day -> day.items().size()).containsExactly(1, 0, 0);
        assertThat(same.notice()).isNull();
        // 다른 권역 날짜만 바뀐 수정: 권역 줄은 다시 만들지만 내 권역 날짜가 그대로라 칸도 그대로, 안내도 없다.
        tripRequestCommandService.revise(guestAccountId, requestId, datesChangedInput());
        ProposalDraftDto otherLeg = commandService.getDraft(plannerId, requestId);
        assertThat(count("select count(*) from proposals where trip_request_id = ?", requestId)).isOne();
        assertThat(otherLeg.days()).extracting(day -> day.items().size()).containsExactly(1, 0, 0);
        assertThat(otherLeg.notice()).isNull();

        commandService.submit(plannerId, fullDraft(requestId, placeId, 0));
        expectCode(() -> tripRequestCommandService.revise(guestAccountId, requestId, input()), "REQUEST_LOCKED");
        expectCode(() -> tripRequestCommandService.delete(guestAccountId, requestId), "REQUEST_LOCKED");
    }

    @Test
    void 의뢰서_날짜가_바뀌면_임시저장은_Day_순서대로_옮기고_줄어든_날의_칸은_마지막_날에_붙인다() {
        long plannerId = planner();
        String guestProvider = "proposal-move-" + UUID.randomUUID();
        long guestAccountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, guestProvider);
        guestFixture.guestProfile(guestProvider);
        long requestId = tripRequestCommandService.create(guestAccountId, input());
        long placeId = libraryPlace(plannerId, "move-place", Set.of(), true);
        commandService.saveDraft(plannerId, requestId, draft(requestId, 0,
                List.of(library("a", placeId, false, 0)),
                List.of(library("b", placeId, false, 0)),
                List.of(library("c", placeId, false, 0))));
        long before = count("select id from proposals where trip_request_id = ?", requestId);

        // 내 권역 기간을 하루 늦추고 하루 줄인다(3일 → 2일).
        tripRequestCommandService.revise(guestAccountId, requestId, new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(zoneIds.get(0)), base.plusDays(1), base.plusDays(2)),
                        new TripRegionInput(String.valueOf(zoneIds.get(1)), base.plusDays(2), base.plusDays(4))),
                2, 1, List.of("힐링", "먹거리"), 150000, List.of("렌터카"), "조용한 곳", List.of(), null));

        ProposalDraftDto moved = commandService.getDraft(plannerId, requestId);
        assertThat(moved.id()).isNotEqualTo(String.valueOf(before));
        assertThat(moved.days()).extracting(DraftDayDto::date)
                .containsExactly(base.plusDays(1).toString(), base.plusDays(2).toString());
        assertThat(moved.days()).extracting(day -> day.items().stream().map(DraftItemDto::id).toList())
                .containsExactly(List.of("a"), List.of("b", "c"));
        assertThat(moved.notice()).isEqualTo("여행자가 여행 날짜를 "
                + label(base) + "~" + label(base.plusDays(2)) + "에서 "
                + label(base.plusDays(1)) + "~" + label(base.plusDays(2)) + "(으)로 바꿨어요. "
                + "작업 중이던 장소는 Day 순서대로 새 날짜에 옮겨 두었어요. 요일이 바뀌었을 수 있으니 휴무·영업 시간을 다시 확인해 주세요. "
                + "줄어든 날의 장소 1곳은 Day 2 끝에 붙여 두었어요.");

        // 옮긴 작업본을 그대로 다시 저장하면 안내는 사라진다.
        ProposalDraftDto saved = commandService.saveDraft(plannerId, requestId, moved);
        assertThat(saved.notice()).isNull();
        assertThat(commandService.getDraft(plannerId, requestId).notice()).isNull();

        // 내 권역이 의뢰서에서 빠지면 그 임시저장은 버린다.
        tripRequestCommandService.revise(guestAccountId, requestId, new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(zoneIds.get(1)), base, base.plusDays(2))),
                2, 1, List.of("힐링"), 150000, List.of(), "", List.of(), null));
        assertThat(count("select count(*) from proposals where trip_request_id = ?", requestId)).isZero();
    }

    static String label(LocalDate date) {
        return date.getMonthValue() + "월 " + date.getDayOfMonth() + "일";
    }

    @Test
    void 같은_플래너가_동시에_처음_제출해도_제안서는_하나다() throws Exception {
        long plannerId = planner();
        long requestId = request();
        long placeId = libraryPlace(plannerId, "concurrent-submit", Set.of(), true);

        List<Object> results = concurrently(
                () -> commandService.submit(plannerId, fullDraft(requestId, placeId, 0)),
                () -> commandService.submit(plannerId, fullDraft(requestId, placeId, 0)));

        // 의뢰서 행 잠금으로 순서대로 처리돼, 늦은 쪽은 먼저 만든 제안서를 다시 제출한다.
        assertThat(results).allSatisfy(result -> assertThat(result).isInstanceOf(Long.class));
        assertThat(results.get(0)).isEqualTo(results.get(1));
        assertThat(count("select count(*) from proposals where trip_request_id = ?", requestId)).isOne();
        assertThat(count("select count(*) from proposal_slots where proposal_id = ?", (Long) results.get(0)))
                .isEqualTo(3);
    }

    @Test
    void 첫_제출과_의뢰서_수정이_동시에_와도_한쪽만_반영되고_FK_오류가_없다() throws Exception {
        long plannerId = planner();
        String guestProvider = "proposal-race-" + UUID.randomUUID();
        long guestAccountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, guestProvider);
        guestFixture.guestProfile(guestProvider);
        long requestId = tripRequestCommandService.create(guestAccountId, input());
        long placeId = libraryPlace(plannerId, "race-place", Set.of(), true);
        commandService.saveDraft(plannerId, requestId, draft(requestId, 0,
                List.of(library("a", placeId, false, 0)), List.of(), List.of()));

        List<Object> results = concurrently(
                () -> commandService.submit(plannerId, fullDraft(requestId, placeId, 0)),
                () -> {
                    tripRequestCommandService.revise(guestAccountId, requestId, datesChangedInput());
                    return "revised";
                });

        Object submit = results.get(0);
        Object revise = results.get(1);
        if (submit instanceof Long) {
            // 제출이 먼저면 의뢰서가 잠기고, 수정이 먼저 끝났으면 새 날짜로 옮긴 작업본으로 제출된다.
            assertThat(revise).isIn("REQUEST_LOCKED", "revised");
            assertThat(count("select count(*) from proposals where trip_request_id = ? and status = 'SUBMITTED'",
                    requestId)).isOne();
        } else {
            // 수정이 먼저: 임시저장은 새 권역 줄로 옮겨지고, 옛 제안서를 붙잡은 제출은 404로 끝난다(새로고침 후 다시 제출).
            assertThat(revise).isEqualTo("revised");
            assertThat(submit).isIn("NOT_FOUND", "INVALID_PROPOSAL_DRAFT");
            assertThat(count("select count(*) from proposals where trip_request_id = ? and status = 'DRAFT'",
                    requestId)).isOne();
        }
    }

    @Test
    void 열람용_가린_칸과_칸_장소는_제출본에서_읽고_임시저장이나_없는_칸은_404() {
        long plannerId = planner();
        long requestId = request();
        long placeId = libraryPlace(plannerId, "price-place", Set.of(), true);
        long proposalId = commandService.submit(plannerId, draft(requestId, 4,
                List.of(library("a", placeId, true, 2)),
                List.of(library("b", placeId, false, 0)),
                List.of(library("c", placeId, true, 3))));
        List<Long> slotIds = jdbcTemplate.queryForList(
                "select id from proposal_slots where proposal_id = ? order by day_no, sort_order", Long.class,
                proposalId);

        // 가린 칸만 Day·순서대로. 여행이 끝나 EXPIRED가 돼도 같은 키 재요청 응답용으로 읽을 수 있다.
        assertThat(blindSlots.getBlindSlotIds(proposalId)).containsExactly(slotIds.get(0), slotIds.get(2));
        // 칸 하나 열기 가격: 전체 열기 가격과 가린 칸 가격만 같은 순서로. 공개 칸은 빠진다.
        ProposalSlotPrices prices = slotPrices.getSlotPrices(proposalId);
        assertThat(prices.fullPrice()).isEqualTo(4);
        assertThat(prices.blindSlots()).containsExactly(
                new BlindSlotPrice(slotIds.get(0), 2), new BlindSlotPrice(slotIds.get(2), 3));
        jdbcTemplate.update("update proposals set status = 'EXPIRED' where id = ?", proposalId);
        assertThat(blindSlots.getBlindSlotIds(proposalId)).containsExactly(slotIds.get(0), slotIds.get(2));
        assertThat(slotPrices.getSlotPrices(proposalId)).isEqualTo(prices);
        jdbcTemplate.update("update proposals set status = 'SUBMITTED' where id = ?", proposalId);

        List<SlotPlace> places = unlockPorts.getSlotPlaces(List.of(slotIds.get(2), slotIds.get(0), slotIds.get(2)));
        assertThat(places).extracting(SlotPlace::slotId).containsExactly(slotIds.get(2), slotIds.get(0), slotIds.get(2));
        assertThat(places.getFirst().requestId()).isEqualTo(requestId);
        assertThat(places.getFirst().name()).isEqualTo("장소함 카페");
        assertThat(places.getFirst().note()).isEqualTo("추천 문구");

        long draftOnlyRequest = request();
        commandService.saveDraft(plannerId, draftOnlyRequest, draft(draftOnlyRequest, 0,
                List.of(library("a", placeId, false, 0)), List.of(), List.of()));
        long draftProposalId = count("select id from proposals where trip_request_id = ?", draftOnlyRequest);

        expectCode(() -> blindSlots.getBlindSlotIds(draftProposalId), "NOT_FOUND");
        expectCode(() -> blindSlots.getBlindSlotIds(999_999_999L), "NOT_FOUND");
        expectCode(() -> slotPrices.getSlotPrices(draftProposalId), "NOT_FOUND");
        expectCode(() -> slotPrices.getSlotPrices(999_999_999L), "NOT_FOUND");
        expectCode(() -> unlockPorts.getSlotPlaces(List.of(slotIds.get(0), 999_999_999L)), "NOT_FOUND");
    }

    @Test
    void 열어_본_제안서_카드는_권역과_제출본_칸_수를_요청한_ID마다_주고_임시저장이나_없는_ID가_섞이면_404() {
        long plannerId = planner();
        long placeId = libraryPlace(plannerId, "card-place", Set.of(), true);
        long otherPlaceId = libraryPlace(plannerId, "card-place-2", Set.of(), true);
        long first = request();
        long second = request();
        long firstProposal = commandService.submit(plannerId, draft(first, 4,
                List.of(library("a", placeId, true, 2), library("a2", otherPlaceId, false, 0)),
                List.of(library("b", placeId, false, 0)),
                List.of(library("c", placeId, true, 3))));
        long secondProposal = commandService.submit(plannerId, draft(second, 0,
                List.of(library("a", placeId, false, 0)),
                List.of(library("b", placeId, false, 0)),
                List.of(library("c", placeId, false, 0))));
        long regionId = count("select region_id from proposals where id = ?", firstProposal);

        Map<Long, ProposalCard> cards = proposalCards.getProposalCards(
                Arrays.asList(secondProposal, firstProposal, null, secondProposal));

        // 요청 순서대로, null은 빼고 중복은 하나로.
        assertThat(cards).containsExactly(
                Map.entry(secondProposal, new ProposalCard(regionId, 3)),
                Map.entry(firstProposal, new ProposalCard(regionId, 4, 2)));
        assertThat(proposalCards.getProposalCards(List.of())).isEmpty();

        long draftOnlyRequest = request();
        commandService.saveDraft(plannerId, draftOnlyRequest, draft(draftOnlyRequest, 0,
                List.of(library("a", placeId, false, 0)), List.of(), List.of()));
        long draftProposalId = count("select id from proposals where trip_request_id = ?", draftOnlyRequest);
        expectCode(() -> proposalCards.getProposalCards(List.of(firstProposal, draftProposalId)), "NOT_FOUND");
        expectCode(() -> proposalCards.getProposalCards(List.of(firstProposal, 999_999_999L)), "NOT_FOUND");
    }

    @Test
    void 의뢰서의_내_일정_후보_칸은_제출된_제안서_전부를_처음_제출한_순서로_주고_임시저장은_뺀다() {
        long requestId = request();
        long freePlanner = planner();
        long mixedPlanner = planner();
        long drafter = planner();
        long freePlace = libraryPlace(freePlanner, "trip-free", Set.of(), true);
        long mixedPlace = libraryPlace(mixedPlanner, "trip-mixed", Set.of(), true);
        long draftPlace = libraryPlace(drafter, "trip-draft", Set.of(), true);
        // 공개 칸만 있는 무료 제안서와 가린 칸이 섞인 제안서. 둘 다 아무도 열지 않았다.
        long free = commandService.submit(freePlanner, fullDraft(requestId, freePlace, 0));
        long mixed = commandService.submit(mixedPlanner, fullDraft(requestId, mixedPlace, 3));
        commandService.saveDraft(drafter, requestId, fullDraft(requestId, draftPlace, 0));

        List<MyPlanSlot> slots = myPlanSlots.getSubmittedSlotsOfTripRequest(requestId);

        assertThat(slots).extracting(MyPlanSlot::proposalId, MyPlanSlot::visitDate, MyPlanSlot::blind)
                .containsExactly(
                        tuple(free, base, false), tuple(free, base.plusDays(1), false),
                        tuple(free, base.plusDays(2), false),
                        tuple(mixed, base, true), tuple(mixed, base.plusDays(1), false),
                        tuple(mixed, base.plusDays(2), false));
        assertThat(myPlanSlots.getSubmittedSlotsOfTripRequest(request())).isEmpty();
    }

    @Test
    void 내_일정_후보_칸은_요청한_제안서_순서와_Day_순서로_주고_가린_칸은_힌트와_이름을_함께_준다() {
        long plannerId = planner();
        long placeId = libraryPlace(plannerId, "my-plan-place", Set.of(), true);
        long otherPlaceId = libraryPlace(plannerId, "my-plan-place-2", Set.of(), true);
        long first = request();
        long second = request();
        long firstProposal = commandService.submit(plannerId, draft(first, 4,
                List.of(library("a", placeId, true, 2), library("a2", otherPlaceId, false, 0)),
                List.of(library("b", placeId, false, 0)),
                List.of(library("c", placeId, true, 3))));
        long secondProposal = commandService.submit(plannerId, draft(second, 0,
                List.of(library("a", placeId, false, 0)),
                List.of(library("b", placeId, false, 0)),
                List.of(library("c", placeId, false, 0))));

        List<MyPlanSlot> slots = myPlanSlots.getSubmittedSlots(
                Arrays.asList(secondProposal, firstProposal, null, secondProposal));

        // 요청 순서대로(null은 빼고 중복은 하나로), 제안서 안에서는 Day·순서대로.
        assertThat(slots).extracting(MyPlanSlot::proposalId, MyPlanSlot::visitDate, MyPlanSlot::blind,
                        MyPlanSlot::hint)
                .containsExactly(
                        tuple(secondProposal, base, false, ""),
                        tuple(secondProposal, base.plusDays(1), false, ""),
                        tuple(secondProposal, base.plusDays(2), false, ""),
                        tuple(firstProposal, base, true, "바다 보이는 곳"),
                        tuple(firstProposal, base, false, ""),
                        tuple(firstProposal, base.plusDays(1), false, ""),
                        tuple(firstProposal, base.plusDays(2), true, "바다 보이는 곳"));
        assertThat(slots).allSatisfy(slot -> {
            assertThat(slot.name()).isEqualTo("장소함 카페");
            assertThat(slot.time()).isIn("10:00", "13:00");
            assertThat(slot.latitude()).isNotNull();
            assertThat(slot.longitude()).isNotNull();
        });
        assertThat(slots.stream().map(MyPlanSlot::slotId).toList()).containsExactlyElementsOf(
                jdbcTemplate.queryForList("select id from proposal_slots where proposal_id in (?, ?) "
                                + "order by case when proposal_id = ? then 0 else 1 end, day_no, sort_order",
                        Long.class, firstProposal, secondProposal, secondProposal));
        assertThat(myPlanSlots.getSubmittedSlots(List.of())).isEmpty();

        long draftOnlyRequest = request();
        commandService.saveDraft(plannerId, draftOnlyRequest, draft(draftOnlyRequest, 0,
                List.of(library("a", placeId, false, 0)), List.of(), List.of()));
        long draftProposalId = count("select id from proposals where trip_request_id = ?", draftOnlyRequest);
        expectCode(() -> myPlanSlots.getSubmittedSlots(List.of(firstProposal, draftProposalId)), "NOT_FOUND");
        expectCode(() -> myPlanSlots.getSubmittedSlots(List.of(firstProposal, 999_999_999L)), "NOT_FOUND");
    }

    @Test
    void 열람_트랜잭션은_먼저_읽은_스냅샷이_아니라_최신_칸을_잠가_읽는다() throws Exception {
        long plannerId = planner();
        long requestId = request();
        long placeId = libraryPlace(plannerId, "snapshot-place", Set.of(), true);
        long proposalId = commandService.submit(plannerId, draft(requestId, 4,
                List.of(library("a", placeId, true, 2)), List.of(library("b", placeId, true, 3)),
                List.of(library("c", placeId, false, 0))));
        long firstSlotId = jdbcTemplate.queryForObject(
                "select min(id) from proposal_slots where proposal_id = ?", Long.class, proposalId);

        List<Object> seen = transactionTemplate.execute(status -> {
            // 열람처럼 먼저 다른 것을 읽어 스냅샷을 만든 뒤, 다른 트랜잭션이 첫 칸 가격을 바꾸고
            // 두 번째 칸을 공개(0원)로 바꿔 커밋한다.
            jdbcTemplate.queryForObject("select count(*) from proposal_slots where proposal_id = ?", Long.class,
                    proposalId);
            Thread other = Thread.ofPlatform().start(() -> {
                jdbcTemplate.update("update proposal_slots set price = 1 where id = ?", firstSlotId);
                jdbcTemplate.update("update proposal_slots set blind = false, price = 0 "
                        + "where proposal_id = ? and blind = true and id <> ?", proposalId, firstSlotId);
            });
            try {
                other.join(10_000);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(interrupted);
            }
            return List.of(slotPrices.getSlotPrices(proposalId).find(firstSlotId).orElseThrow().price(),
                    blindSlots.getBlindSlotIds(proposalId));
        });

        // 일반 조회면 MySQL(REPEATABLE READ)에서 바뀌기 전 가격 2와 가린 칸 2개가 보인다.
        assertThat(seen.get(0)).isEqualTo(1);
        assertThat(seen.get(1)).isEqualTo(List.of(firstSlotId));

        // 재요청 응답처럼 읽기 전용 트랜잭션에서도 잠금 조회가 된다.
        TransactionTemplate readOnly = new TransactionTemplate(transactionTemplate.getTransactionManager());
        readOnly.setReadOnly(true);
        ProposalSlotPrices readOnlyPrices = readOnly.execute(status -> slotPrices.getSlotPrices(proposalId));
        assertThat(readOnlyPrices.blindSlots()).extracting(BlindSlotPrice::slotId).containsExactly(firstSlotId);
    }

    @Test
    void 첫_열람은_제안서를_LOCKED로_바꾸고_이후_수정을_막으며_롤백되면_취소된다() {
        long plannerId = planner();
        long requestId = request();
        long placeId = libraryPlace(plannerId, "unlock-place", Set.of(), true);
        long proposalId = commandService.submit(plannerId, fullDraft(requestId, placeId, 3));

        assertThatThrownBy(() -> unlockPorts.lockForUnlock(proposalId))
                .isInstanceOf(org.springframework.transaction.IllegalTransactionStateException.class);

        // 열람이 실패해 롤백되면 LOCKED 전환도 취소된다.
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            unlockPorts.lockForUnlock(proposalId);
            throw new IllegalStateException("잔액 부족");
        })).isInstanceOf(IllegalStateException.class);
        assertThat(status(proposalId)).isEqualTo("SUBMITTED");

        ProposalUnlockTarget first = transactionTemplate.execute(status -> unlockPorts.lockForUnlock(proposalId));
        ProposalUnlockTarget second = transactionTemplate.execute(status -> unlockPorts.lockForUnlock(proposalId));
        assertThat(first.firstUnlock()).isTrue();
        assertThat(first.plannerId()).isEqualTo(plannerId);
        assertThat(first.fullPriceOriginal()).isEqualTo(3);
        assertThat(second.firstUnlock()).isFalse();
        assertThat(status(proposalId)).isEqualTo("LOCKED");
        expectCode(() -> commandService.submit(plannerId, fullDraft(requestId, placeId, 0)), "PROPOSAL_LOCKED");
    }

    @Test
    void 열람과_다시_제출이_동시에_와도_열람된_칸은_바뀌지_않는다() throws Exception {
        long plannerId = planner();
        long requestId = request();
        long placeId = libraryPlace(plannerId, "unlock-race", Set.of(), true);
        long proposalId = commandService.submit(plannerId, fullDraft(requestId, placeId, 3));

        List<Object> results = concurrently(
                () -> transactionTemplate.execute(status -> unlockPorts.lockForUnlock(proposalId).firstUnlock()),
                () -> commandService.submit(plannerId, fullDraft(requestId, placeId, 0)));

        assertThat(results.get(0)).isEqualTo(true);
        assertThat(status(proposalId)).isEqualTo("LOCKED");
        if (results.get(1) instanceof Long) {
            // 다시 제출이 먼저 끝났으면 열람은 바뀐 제출본(가린 칸 없음)을 잠갔다.
            assertThat(count("select count(*) from proposal_slots where proposal_id = ? and blind = true",
                    proposalId)).isZero();
        } else {
            assertThat(results.get(1)).isEqualTo("PROPOSAL_LOCKED");
            assertThat(count("select count(*) from proposal_slots where proposal_id = ? and blind = true",
                    proposalId)).isOne();
        }
    }

    // --- fixtures ---

    /** 두 작업을 동시에 시작해 결과 값 또는 ApiException code를 돌려준다. 그 밖의 예외는 테스트 실패다. */
    static List<Object> concurrently(java.util.concurrent.Callable<?> first, java.util.concurrent.Callable<?> second)
            throws Exception {
        java.util.concurrent.ExecutorService executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        try {
            List<java.util.concurrent.Future<Object>> futures = new ArrayList<>();
            for (java.util.concurrent.Callable<?> task : List.of(first, second)) {
                futures.add(executor.submit(() -> {
                    start.await();
                    try {
                        return task.call();
                    } catch (ApiException exception) {
                        return exception.errorCode().code();
                    }
                }));
            }
            start.countDown();
            List<Object> results = new ArrayList<>();
            for (java.util.concurrent.Future<Object> future : futures) {
                results.add(future.get(30, java.util.concurrent.TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }

    long planner() {
        long accountId = accountLinkService.findOrCreateAccount(
                AuthProvider.GOOGLE, "proposal-planner-" + UUID.randomUUID());
        return plannerProfileService.onboard(accountId, zoneIds.get(0)).plannerId();
    }

    long trialPlanner() {
        long accountId = accountLinkService.findOrCreateAccount(
                AuthProvider.GOOGLE, "proposal-planner-" + UUID.randomUUID());
        long plannerId = plannerProfileService.onboard(accountId, zoneIds.get(0)).plannerId();
        subscriptionService.startTrial(plannerId, accountId);
        return plannerId;
    }

    long request() {
        String providerId = "proposal-guest-" + UUID.randomUUID();
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, providerId);
        guestFixture.guestProfile(providerId);
        return tripRequestCommandService.create(accountId, input());
    }

    TripRequestInput input() {
        return new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(zoneIds.get(0)), base, base.plusDays(2)),
                        new TripRegionInput(String.valueOf(zoneIds.get(1)), base.plusDays(2), base.plusDays(4))),
                2, 1, List.of("힐링", "먹거리"), 150000, List.of("렌터카"), "조용한 곳", List.of(), null);
    }

    TripRequestInput notesChangedInput() {
        return new TripRequestInput(input().regions(), 2, 1, List.of("먹거리", "힐링"), 200000, List.of("렌터카"),
                "조용한 곳, 아침은 가볍게", List.of(), null);
    }

    TripRequestInput datesChangedInput() {
        return new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(zoneIds.get(0)), base, base.plusDays(2)),
                        new TripRegionInput(String.valueOf(zoneIds.get(1)), base.plusDays(2), base.plusDays(5))),
                2, 1, List.of("힐링", "먹거리"), 150000, List.of("렌터카"), "조용한 곳", List.of(), null);
    }

    long libraryPlace(long plannerId, String kakaoPlaceId, Set<ClosedDay> closedDays, boolean confirmed) {
        return libraryPlace(plannerId, kakaoPlaceId, PlaceCategory.CAFE, closedDays, confirmed);
    }

    long libraryPlace(long plannerId, String kakaoPlaceId, PlaceCategory category) {
        return libraryPlace(plannerId, kakaoPlaceId, category, Set.of(), true);
    }

    long libraryPlace(long plannerId, String kakaoPlaceId, PlaceCategory category, Set<ClosedDay> closedDays,
            boolean confirmed) {
        return placeLibraryCommandService.register(plannerId, new PlaceRegistrationCommand(
                kakaoPlaceId.substring(0, Math.min(kakaoPlaceId.length(), 12)) + "-" + UUID.randomUUID(), "장소함 카페", category, "음식점 > 카페",
                "033-123-4567", "강원특별자치도 강릉시 창해로 1", null,
                LIBRARY_LONGITUDE, LIBRARY_LATITUDE,
                "https://place.map.kakao.com/123", "내부 메모", closedDays, confirmed)).id();
    }

    static KakaoPlaceSnapshot kakaoPlace(String kakaoPlaceId) {
        return new KakaoPlaceSnapshot(kakaoPlaceId, "카카오 식당", PlaceCategory.RESTAURANT, "음식점 > 한식",
                null, "강원특별자치도 강릉시 경강로 1", "강원특별자치도 강릉시 경강로 1",
                KAKAO_LONGITUDE, KAKAO_LATITUDE, "https://place.map.kakao.com/9");
    }

    ProposalDraftDto fullDraft(long requestId, long placeId, int blindPrice) {
        return draft(requestId, blindPrice,
                List.of(library("a", placeId, blindPrice > 0, blindPrice)),
                List.of(library("b", placeId, false, 0)),
                List.of(library("c", placeId, false, 0)));
    }

    ProposalDraftDto draft(long requestId, int fullPrice, List<DraftItemDto> day1, List<DraftItemDto> day2,
            List<DraftItemDto> day3) {
        List<List<DraftItemDto>> items = List.of(day1, day2, day3);
        List<DraftDayDto> days = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            days.add(new DraftDayDto(i + 1, base.plusDays(i).toString(), spaced(items.get(i))));
        }
        return new ProposalDraftDto(null, String.valueOf(requestId), days, fullPrice, null);
    }

    /**
     * library()의 기본 시각(10:00) 칸이 같은 날 앞 칸보다 늦지 않으면 3시간 뒤로 민다. 제출 검증의 이동 시간 규칙에 걸리지 않게 한다.
     * at()으로 시각을 정한 칸은 그대로 둔다(이동 시간 규칙을 시험할 때).
     */
    static List<DraftItemDto> spaced(List<DraftItemDto> items) {
        return spaced(items, "10:00");
    }

    static List<DraftItemDto> spaced(List<DraftItemDto> items, String defaultTime) {
        List<DraftItemDto> result = new ArrayList<>();
        java.time.LocalTime previous = null;
        for (DraftItemDto item : items) {
            java.time.LocalTime time = java.time.LocalTime.parse(item.time());
            if (previous != null && !time.isAfter(previous) && defaultTime.equals(item.time())) {
                time = previous.plusHours(3);
            }
            previous = time;
            result.add(new DraftItemDto(item.id(), item.source(), item.placeId(), item.placeToken(), item.kakaoId(),
                    item.name(), item.category(), time.toString(), item.meal(), item.memo(), item.blind(),
                    item.ownerRecommended(), item.price(), item.hint(), item.response(), item.closedDays(),
                    item.operatingInfoConfirmed(), item.openingHours()));
        }
        return result;
    }

    static DraftItemDto library(String id, long placeId, boolean blind, int price) {
        return new DraftItemDto(id, "LIBRARY", String.valueOf(placeId), null, null, null, null, "10:00", "점심",
                "추천 문구", blind, false, price, blind ? "바다 보이는 곳" : "", "", List.of(), null);
    }

    static DraftItemDto direct(String id, String token, String kakaoId, boolean confirmed, List<String> closedDays) {
        return new DraftItemDto(id, "KAKAO_DIRECT", null, token, kakaoId, null, null, "18:30", null,
                "", false, false, 0, "", "", closedDays, confirmed);
    }

    long count(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, Long.class, args);
    }

    String status(long proposalId) {
        return jdbcTemplate.queryForObject("select status from proposals where id = ?", String.class, proposalId);
    }

    static void expectCode(Runnable call, String code) {
        assertThatThrownBy(call::run)
                .isInstanceOf(ApiException.class)
                .satisfies(exception -> assertThat(((ApiException) exception).errorCode().code()).isEqualTo(code));
    }

    private static List<ProposalSummaryResponse.RouteDay> routeOf(ProposalDetailResponse detail) {
        return detail.days().stream()
                .map(day -> new ProposalSummaryResponse.RouteDay(day.day(), day.slots().stream()
                        .map(slot -> new ProposalSummaryResponse.RoutePoint(slot.mapPos().x(), slot.mapPos().y(),
                                slot.unlocked()))
                        .toList()))
                .toList();
    }
}
