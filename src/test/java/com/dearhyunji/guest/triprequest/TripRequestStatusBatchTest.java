package com.dearhyunji.guest.triprequest;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.service.AccountLinkService;
import com.dearhyunji.common.time.TimeConfig;
import com.dearhyunji.guest.triprequest.dto.TripRegionInput;
import com.dearhyunji.guest.triprequest.dto.TripRequestInput;
import com.dearhyunji.guest.triprequest.service.TripRequestCommandService;
import com.dearhyunji.guest.triprequest.service.TripRequestStatusBatch;
import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
class TripRequestStatusBatchTest {

    @Autowired
    TripRequestStatusBatch batch;

    @Autowired
    TripRequestCommandService commandService;

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    GuestFixture guestFixture;

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    void 마감_시각이_지나면_마감하고_여행_끝난_다음_날_여행_완료_14일_뒤_종료() {
        LocalDateTime now = LocalDateTime.now(TimeConfig.BUSINESS_ZONE);
        LocalDate today = now.toLocalDate();
        long accountId = account("batch-owner");
        long future = create(accountId);
        long due = create(accountId);
        long lastDay = create(accountId);
        long traveled = create(accountId);
        long reviewEnds = create(accountId);
        long reviewOpen = create(accountId);

        moveTrip(due, today.minusDays(1), "OPEN");
        moveTrip(lastDay, today, "OPEN");
        moveTrip(traveled, today.minusDays(1), "CLOSED");
        moveTrip(reviewEnds, today.minusDays(15), "TRAVELED");
        moveTrip(reviewOpen, today.minusDays(14), "TRAVELED");

        batch.run(now);

        assertThat(status(future)).isEqualTo("OPEN");
        assertThat(status(due)).isEqualTo("TRAVELED");
        assertThat(closedAt(due)).isNotNull();
        assertThat(status(lastDay)).isEqualTo(now.toLocalTime().isBefore(LocalTime.of(23, 59)) ? "OPEN" : "CLOSED");
        assertThat(status(traveled)).isEqualTo("TRAVELED");
        assertThat(status(reviewEnds)).isEqualTo("ENDED");
        assertThat(status(reviewOpen)).isEqualTo("TRAVELED");
    }

    @Test
    void 같은_시각에_다시_돌려도_결과가_같다() {
        LocalDateTime now = LocalDateTime.now(TimeConfig.BUSINESS_ZONE);
        long id = create(account("batch-rerun"));
        moveTrip(id, now.toLocalDate().minusDays(1), "OPEN");

        batch.run(now);
        batch.run(now);

        assertThat(status(id)).isEqualTo("TRAVELED");
        assertThat(closedAt(id)).isNotNull();
    }

    private long account(String providerId) {
        guestFixture.guestProfile(providerId);
        return accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, providerId);
    }

    private long create(long accountId) {
        LocalDate start = LocalDate.now(TimeConfig.BUSINESS_ZONE).plusDays(40);
        return commandService.create(accountId, new TripRequestInput(
                List.of(new TripRegionInput(String.valueOf(guestFixture.travelZoneId()), start, start.plusDays(1))),
                1, 0, List.of("먹거리"), 0, List.of(), "", List.of(), null));
    }

    private void moveTrip(long id, LocalDate end, String status) {
        jdbcTemplate.update("update trip_requests set start_date = ?, end_date = ?, auto_close_at = ?, status = ? "
                + "where id = ?", end.minusDays(1), end, asStored(end.atTime(23, 59)), status, id);
    }

    static LocalDateTime asStored(LocalDateTime time) {
        return time.atZone(ZoneId.systemDefault()).withZoneSameInstant(TimeConfig.BUSINESS_ZONE).toLocalDateTime();
    }

    private String status(long id) {
        return jdbcTemplate.queryForObject("select status from trip_requests where id = ?", String.class, id);
    }

    private Object closedAt(long id) {
        return jdbcTemplate.queryForObject("select closed_at from trip_requests where id = ?", Object.class, id);
    }
}
