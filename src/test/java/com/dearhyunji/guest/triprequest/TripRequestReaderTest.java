package com.dearhyunji.guest.triprequest;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.triprequest.domain.Transport;
import com.dearhyunji.guest.triprequest.domain.TripPurpose;
import com.dearhyunji.guest.triprequest.domain.TripRequestStatus;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.guest.triprequest.service.port.TripRequestReader;
import com.dearhyunji.guest.triprequest.service.port.TripRequestView;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
class TripRequestReaderTest {

    @Autowired
    TripRequestReader reader;

    @Autowired
    TripRequestCommandService commandService;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    List<Long> zoneIds;
    LocalDate base;

    @BeforeEach
    void setUp() {
        zoneIds = jdbcTemplate.queryForList(
                "select id from regions where type = 'TRAVEL_ZONE' and active = true order by id limit 3", Long.class);
        base = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(30);
    }

    @Test
    void 의뢰서_ID와_플래너_권역으로_그_권역_줄과_의뢰서_내용을_읽는다() {
        long id = request("reader-owner");

        TripRequestView view = reader.findForProposal(id, zoneIds.get(1)).orElseThrow();

        long rowId = jdbcTemplate.queryForObject(
                "select id from trip_request_regions where trip_request_id = ? and region_id = ?", Long.class,
                id, zoneIds.get(1));
        assertThat(view.tripRequestId()).isEqualTo(id);
        assertThat(view.tripRequestRegionId()).isEqualTo(rowId);
        assertThat(view.regionId()).isEqualTo(zoneIds.get(1));
        assertThat(view.regionStartDate()).isEqualTo(base.plusDays(2));
        assertThat(view.regionEndDate()).isEqualTo(base.plusDays(4));
        assertThat(view.status()).isEqualTo(TripRequestStatus.OPEN);
        assertThat(view.autoCloseAt()).isEqualTo(base.plusDays(4).atTime(23, 59));
        assertThat(view.women()).isEqualTo(2);
        assertThat(view.men()).isEqualTo(1);
        assertThat(view.budgetPerPersonWon()).isEqualTo(150000);
        assertThat(view.purposes()).containsExactly(TripPurpose.fromLabel("힐링"), TripPurpose.fromLabel("먹거리"));
        assertThat(view.excludedTransports()).isEqualTo(Set.of(Transport.fromLabel("렌터카")));
        assertThat(view.notes()).isEqualTo("조용한 곳");
    }

    @Test
    void 없는_의뢰서나_의뢰서에_없는_권역이면_빈_값() {
        long id = request("reader-missing");

        assertThat(reader.findForProposal(id, zoneIds.get(2))).isEmpty();
        assertThat(reader.findForProposal(999_999_999L, zoneIds.get(0))).isEmpty();
    }

    long request(String providerId) {
        long accountId = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, providerId);
        guestFixture.guestProfile(providerId);
        return commandService.create(accountId, new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(zoneIds.get(0)), base, base.plusDays(2)),
                        new TripRegionInput(String.valueOf(zoneIds.get(1)), base.plusDays(2), base.plusDays(4))),
                2, 1, List.of("힐링", "먹거리"), 150000, List.of("렌터카"), "조용한 곳", List.of(), null));
    }
}
