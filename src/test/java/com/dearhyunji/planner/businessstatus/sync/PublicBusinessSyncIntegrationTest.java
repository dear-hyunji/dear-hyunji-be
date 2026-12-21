package com.dearhyunji.planner.businessstatus.sync;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.planner.profile.service.PlannerProfileService;
import com.dearhyunji.region.dto.RegionGroupResponse;
import com.dearhyunji.region.service.RegionQueryService;
import com.dearhyunji.planner.businessstatus.domain.BusinessLicenseStatus;
import com.dearhyunji.planner.businessstatus.domain.PublicBusinessRecord;
import com.dearhyunji.planner.businessstatus.domain.PublicBusinessSource;
import com.dearhyunji.planner.businessstatus.service.PublicDataBusinessStatusVerifier;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.library.domain.PlaceLibraryItem;
import com.dearhyunji.planner.library.domain.PlaceVerificationStatus;
import com.dearhyunji.planner.library.repository.PlaceLibraryItemRepository;
import com.dearhyunji.planner.library.service.PlaceLibraryRecheckService;
import com.dearhyunji.planner.library.service.port.BusinessVerification.Result;
import com.dearhyunji.planner.library.client.KakaoPlaceSnapshot;

/** 인허가데이터 파일 초기 적재·일간 동기화가 같은 upsert로 쌓이고, 쌓인 데이터로 실제 매칭이 되는지. */
@ActiveProfiles("test")
@SpringBootTest
class PublicBusinessSyncIntegrationTest {

    // 2026-12-09 일반음식점 API 실제 응답 좌표(서울 중구 소공로 63 신세계백화점 본점, TmCoordinateConverterTest와 같음)
    static final String SHINSEGAE_X = "198263.90839194";
    static final String SHINSEGAE_Y = "450960.762964932";
    static final PublicBusinessSource FOOD = PublicBusinessSource.GENERAL_RESTAURANT;

    @TempDir
    Path dir;

    @Autowired
    PublicBusinessLicenseWriter writer;

    @Autowired
    PublicBusinessSyncStateStore states;

    @Autowired
    PublicBusinessFileImporter importer;

    @Autowired
    PublicDataBusinessStatusVerifier verifier;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Autowired
    PlaceLibraryRecheckService recheckService;

    @Autowired
    PlaceLibraryItemRepository places;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    PlannerProfileService plannerProfileService;

    @Autowired
    RegionQueryService regionQueryService;

    LocalDate today;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("delete from public_business_licenses");
        jdbcTemplate.update("delete from public_business_sync_states");
        today = LocalDate.now(TimeConfig.BUSINESS_ZONE);
    }

    @Test
    void 원천_갱신_시점이_더_새로울_때만_덮어쓰고_같은_묶음의_중복은_가장_새_값만_쓴다() {
        LocalDateTime t1 = LocalDateTime.of(2026, 12, 10, 9, 0);
        LocalDateTime now = LocalDateTime.of(2026, 12, 21, 4, 10);

        assertThat(writer.upsert(FOOD, List.of(record("m-1", "첫 이름", t1)), now))
                .isEqualTo(new PublicBusinessLicenseWriter.Result(1, 0, 0));
        // 같은 시점, 더 옛 시점은 덮지 않는다.
        assertThat(writer.upsert(FOOD, List.of(record("m-1", "같은 시점", t1), record("m-1", "옛 값", t1.minusDays(1))),
                now)).isEqualTo(new PublicBusinessLicenseWriter.Result(0, 0, 2));
        assertThat(name("m-1")).isEqualTo("첫 이름");

        assertThat(writer.upsert(FOOD, List.of(record("m-1", "새 이름", t1.plusDays(1)),
                record("m-2", "중복 옛", t1), record("m-2", "중복 새", t1.plusHours(1))), now))
                .isEqualTo(new PublicBusinessLicenseWriter.Result(1, 1, 1));
        assertThat(name("m-1")).isEqualTo("새 이름");
        assertThat(name("m-2")).isEqualTo("중복 새");
        // 다른 업종의 같은 관리번호는 다른 행이다.
        assertThat(writer.upsert(PublicBusinessSource.BAKERY, List.of(record("m-1", "빵집", t1)), now).inserted())
                .isEqualTo(1);
    }

    @Test
    void 한글_열_MS949_파일을_적재하면_오래전_폐업과_읽을_수_없는_행은_빼고_실제_매칭이_된다() throws Exception {
        String recentClosed = today.minusYears(1).format(DateTimeFormatter.BASIC_ISO_DATE);
        String oldClosed = today.minusYears(10).format(DateTimeFormatter.BASIC_ISO_DATE);
        Path file = dir.resolve("general.csv");
        Files.write(file, String.join("\r\n",
                "번호,개방자치단체코드,관리번호,영업상태구분코드,영업상태명,폐업일자,소재지전체주소,도로명전체주소,사업장명,"
                        + "데이터갱신일자,좌표정보(x),좌표정보(y)",
                "1,3000000,3000000-101-2020-00001,01,영업/정상,,서울특별시 중구 충무로1가 52-5,"
                        + "\"서울특별시 중구 소공로 63, 지하1층 (충무로1가)\",소공 국수,2026-12-10 09:00:00.0,"
                        + SHINSEGAE_X + "," + SHINSEGAE_Y,
                "2,3000000,3000000-101-2020-00002,03,폐업," + recentClosed + ",,서울특별시 중구 소공로 63,"
                        + "\"닫은 집, 본점\",2026-12-12 10:00:00.0,,",
                "3,3000000,3000000-101-2010-00003,03,폐업," + oldClosed + ",,서울특별시 중구 소공로 63,오래전 집,"
                        + "2016-01-01 00:00:00.0,,",
                "4,3000000,,01,영업/정상,,,,관리번호 없음,2026-12-11 00:00:00.0,,")
                .getBytes(CsvRecordReader.MS949));

        PublicBusinessFileImporter.Result dryRun = importer.importFile(FOOD, file, null, true);
        assertThat(dryRun.rows()).isEqualTo(4);
        assertThat(dryRun.kept()).isEqualTo(2);
        assertThat(count()).isZero();

        PublicBusinessFileImporter.Result result = importer.importFile(FOOD, file, null, false);

        assertThat(result.invalid()).isEqualTo(1);
        assertThat(result.oldClosed()).isEqualTo(1);
        assertThat(result.inserted()).isEqualTo(2);
        assertThat(name("3000000-101-2020-00002")).isEqualTo("닫은 집, 본점");
        assertThat(jdbcTemplate.queryForObject("select status from public_business_licenses where management_no = ?",
                String.class, "3000000-101-2020-00002")).isEqualTo(BusinessLicenseStatus.CLOSED.name());
        // 일간 동기화는 파일의 가장 늦은 갱신 시점부터 이어 읽는다.
        assertThat(states.lastSuccessPoint(FOOD)).contains(LocalDateTime.of(2026, 12, 12, 10, 0));
        // 다시 돌려도 바뀌는 것이 없다.
        assertThat(importer.importFile(FOOD, file, null, false).unchanged()).isEqualTo(2);

        // 카카오 장소(신세계 본점 자리)가 적재한 영업 중 사업장과 강하게 일치한다.
        KakaoPlaceSnapshot place = new KakaoPlaceSnapshot("k-sogong", "소공 국수", PlaceCategory.RESTAURANT,
                "음식점 > 한식", null, "서울 중구 충무로1가 52-5", "서울 중구 소공로 63",
                new BigDecimal("126.98100000"), new BigDecimal("37.56100000"), "https://place.map.kakao.com/1");
        assertThat(verifier.verify(place).result()).isEqualTo(Result.VERIFIED_OPEN);
        assertThat(verifier.verify(place).publicDataId()).isEqualTo("3000000-101-2020-00001");
    }

    @Test
    void 적재_전에_등록한_장소는_재확인하면_공공데이터_확인으로_올라가고_보관한_장소와_dry_run은_그대로다() {
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, "recheck-" + UUID.randomUUID());
        RegionGroupResponse group = regionQueryService.getActiveRegionTree().getFirst();
        long plannerId = plannerProfileService.onboard(accountId,
                Long.parseLong(group.travelZones().getFirst().id())).plannerId();
        LocalDateTime before = LocalDateTime.of(2026, 12, 1, 9, 0);
        PlaceLibraryItem open = places.saveAndFlush(sogong(plannerId, "k-recheck-open", before));
        PlaceLibraryItem archived = sogong(plannerId, "k-recheck-archived", before);
        archived.archive(before);
        archived = places.saveAndFlush(archived);
        assertThat(open.getVerificationStatus()).isEqualTo(PlaceVerificationStatus.KAKAO_ONLY);

        writer.upsert(FOOD, List.of(new PublicBusinessRecord("3000000-101-2020-00001", "3000000", "소공 국수",
                "서울특별시 중구 소공로 63", "서울특별시 중구 충무로1가 52-5", BusinessLicenseStatus.OPEN, "01", null,
                new BigDecimal("37.56100000"), new BigDecimal("126.98100000"), LocalDateTime.of(2026, 12, 10, 9, 0))),
                LocalDateTime.now());

        PlaceLibraryRecheckService.Result dryRun = recheckService.recheckActive(true);
        assertThat(dryRun.changed()).isGreaterThanOrEqualTo(1);
        assertThat(places.findById(open.getId()).orElseThrow().getVerificationStatus())
                .isEqualTo(PlaceVerificationStatus.KAKAO_ONLY);

        recheckService.recheckActive(false);
        PlaceLibraryItem rechecked = places.findById(open.getId()).orElseThrow();
        assertThat(rechecked.getVerificationStatus()).isEqualTo(PlaceVerificationStatus.PUBLIC_DATA_VERIFIED);
        assertThat(rechecked.getPublicDataId()).isEqualTo("3000000-101-2020-00001");
        assertThat(places.findById(archived.getId()).orElseThrow().getVerificationStatus())
                .isEqualTo(PlaceVerificationStatus.KAKAO_ONLY);

        // 다시 돌리면 결과가 같아 쓰지 않는다(version이 그대로라 편집 중인 화면과 부딪히지 않음).
        long version = rechecked.getVersion();
        recheckService.recheckActive(false);
        assertThat(places.findById(open.getId()).orElseThrow().getVersion()).isEqualTo(version);
    }

    private static PlaceLibraryItem sogong(long plannerId, String kakaoPlaceId, LocalDateTime now) {
        return PlaceLibraryItem.register(plannerId, kakaoPlaceId, "소공 국수", PlaceCategory.RESTAURANT, "음식점 > 한식",
                null, "서울 중구 충무로1가 52-5", "서울 중구 소공로 63", new BigDecimal("126.98100000"),
                new BigDecimal("37.56100000"), "https://place.map.kakao.com/1", "", Set.of(), false, now);
    }

    @Test
    void 일간_동기화는_마지막_성공_시점에서_3일_앞부터_페이지를_다_읽고_실패한_업종은_기준_시점을_올리지_않는다() {
        LocalDateTime point = LocalDateTime.of(2026, 12, 18, 4, 10);
        LocalDateTime now = LocalDateTime.of(2026, 12, 21, 4, 10);
        states.markSuccess(FOOD, point, point);
        states.markSuccess(PublicBusinessSource.BAKERY, point, point);
        FakeApi api = new FakeApi();
        api.pages.put(1, new PublicBusinessApi.Page(3, List.of(item("s-1", "영업/정상", ""), item("s-2", "영업/정상", ""))));
        api.pages.put(2, new PublicBusinessApi.Page(3, List.of(item("s-3", "폐업", "20100101"))));
        PublicBusinessSyncService service = service(api, "test-key", now);

        List<PublicBusinessSyncService.SourceResult> results = service.syncAll();

        assertThat(results).extracting(PublicBusinessSyncService.SourceResult::outcome).containsExactly(
                PublicBusinessSyncService.Outcome.SYNCED, // GENERAL_RESTAURANT
                PublicBusinessSyncService.Outcome.SKIPPED, // TOURIST_RESTAURANT: 경로 없음
                PublicBusinessSyncService.Outcome.SKIPPED, // REST_RESTAURANT: 경로 없음
                PublicBusinessSyncService.Outcome.FAILED, // BAKERY
                PublicBusinessSyncService.Outcome.SKIPPED, // LODGING: 초기 적재 기록 없음
                PublicBusinessSyncService.Outcome.SKIPPED,
                PublicBusinessSyncService.Outcome.SKIPPED);
        assertThat(api.calls).containsExactly("LOCALDATA_GENERAL_RESTAURANT p1 " + point.minusDays(3),
                "LOCALDATA_GENERAL_RESTAURANT p2 " + point.minusDays(3), "LOCALDATA_BAKERY p1 " + point.minusDays(3));
        // 10년 전 폐업(s-3)은 넣지 않는다.
        assertThat(results.getFirst().written().inserted()).isEqualTo(2);
        assertThat(states.lastSuccessPoint(FOOD)).contains(now);
        assertThat(states.lastSuccessPoint(PublicBusinessSource.BAKERY)).contains(point);
        assertThat(jdbcTemplate.queryForObject("select last_error from public_business_sync_states where source = ?",
                String.class, "LOCALDATA_BAKERY")).isEqualTo("LOCALDATA_BAKERY HTTP 500");
    }

    @Test
    void 서비스_키가_없으면_아무것도_부르지_않는다() {
        FakeApi api = new FakeApi();
        assertThat(service(api, "", LocalDateTime.of(2026, 12, 21, 4, 10)).syncAll()).isEmpty();
        assertThat(api.calls).isEmpty();
    }

    // --- fixtures ---

    PublicBusinessSyncService service(FakeApi api, String key, LocalDateTime now) {
        PublicBusinessSyncProperties properties = new PublicBusinessSyncProperties(key, URI.create("https://x"),
                Map.of(FOOD, "general_restaurants", PublicBusinessSource.BAKERY, "bakeries",
                        PublicBusinessSource.LODGING, "lodgings"),
                2, 3, 10, 3, null, null);
        Clock clock = Clock.fixed(now.atZone(TimeConfig.BUSINESS_ZONE).toInstant(), ZoneId.of("Asia/Seoul"));
        return new PublicBusinessSyncService(properties, api, writer, states, clock);
    }

    static Map<String, String> item(String managementNo, String status, String closedDate) {
        return Map.of("MNG_NO", managementNo, "OPN_ATMY_GRP_CD", "3000000", "BPLC_NM", "동기화 식당 " + managementNo,
                "SALS_STTS_NM", status, "CLSBIZ_YMD", closedDate.isEmpty() ? "" : PublicBusinessFileImporter.apiDate(closedDate),
                "DAT_UPDT_PNT", "2026-12-20 01:00:00", "CRD_INFO_X", "", "CRD_INFO_Y", "");
    }

    static PublicBusinessRecord record(String managementNo, String name, LocalDateTime updatedAt) {
        return new PublicBusinessRecord(managementNo, "3000000", name, "서울특별시 중구 소공로 63", null,
                BusinessLicenseStatus.OPEN, "01", null, null, null, updatedAt);
    }

    String name(String managementNo) {
        return jdbcTemplate.queryForObject(
                "select business_name from public_business_licenses where management_no = ? and source = ?",
                String.class, managementNo, FOOD.value());
    }

    long count() {
        return jdbcTemplate.queryForObject("select count(*) from public_business_licenses", Long.class);
    }

    static final class FakeApi implements PublicBusinessApi {

        final Map<Integer, Page> pages = new java.util.HashMap<>();
        final List<String> calls = new ArrayList<>();

        @Override
        public Page fetch(PublicBusinessSource source, String path, int pageNo, int pageSize,
                LocalDateTime updatedSince) {
            calls.add(source.value() + " p" + pageNo + " " + updatedSince);
            if (source == PublicBusinessSource.BAKERY) {
                throw new PublicBusinessApiException("LOCALDATA_BAKERY HTTP 500");
            }
            return pages.getOrDefault(pageNo, new Page(0, List.of()));
        }
    }
}
