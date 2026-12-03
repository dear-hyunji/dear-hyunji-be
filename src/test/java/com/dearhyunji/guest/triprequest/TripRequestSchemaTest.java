package com.dearhyunji.guest.triprequest;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.support.GuestFixture;

@ActiveProfiles("test")
@SpringBootTest
@Transactional
class TripRequestSchemaTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private GuestFixture guestFixture;

    private long guestProfileId;
    private List<Long> zoneIds;

    @BeforeEach
    void setUp() {
        guestProfileId = guestFixture.guestProfile("schema-" + System.nanoTime());
        zoneIds = jdbcTemplate.queryForList(
                "select id from regions where type = 'TRAVEL_ZONE' order by id limit 4", Long.class);
    }

    @Test
    void 권역_세_개까지_저장된다() {
        long requestId = insertRequest("2026-12-10", "2026-12-18", 1, 1, "OPEN");

        assertThatCode(() -> {
            insertZone(requestId, zoneIds.get(0), "2026-12-10", "2026-12-12", 1);
            insertZone(requestId, zoneIds.get(1), "2026-12-14", "2026-12-15", 2);
            insertZone(requestId, zoneIds.get(2), "2026-12-16", "2026-12-18", 3);
        }).doesNotThrowAnyException();
    }

    @Test
    void 네_번째_권역은_막힌다() {
        long requestId = insertRequest("2026-12-10", "2026-12-18", 1, 0, "OPEN");

        assertThatThrownBy(() -> insertZone(requestId, zoneIds.get(3), "2026-12-17", "2026-12-18", 4))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 같은_권역과_같은_순서는_한_번만_들어간다() {
        long requestId = insertRequest("2026-12-10", "2026-12-15", 0, 2, "OPEN");
        insertZone(requestId, zoneIds.get(0), "2026-12-10", "2026-12-12", 1);

        assertThatThrownBy(() -> insertZone(requestId, zoneIds.get(0), "2026-12-14", "2026-12-15", 2))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertZone(requestId, zoneIds.get(1), "2026-12-14", "2026-12-15", 1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void 기간_인원_상태_CHECK를_어기면_막힌다() {
        assertThatThrownBy(() -> insertRequest("2026-12-12", "2026-12-10", 1, 0, "OPEN"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertRequest("2026-12-10", "2026-12-12", 0, 0, "OPEN"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> insertRequest("2026-12-10", "2026-12-12", 1, 0, "DRAFT"))
                .isInstanceOf(DataIntegrityViolationException.class);

        long requestId = insertRequest("2026-12-10", "2026-12-12", 1, 0, "OPEN");
        assertThatThrownBy(() -> insertZone(requestId, zoneIds.get(0), "2026-12-12", "2026-12-10", 1))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private long insertRequest(String startDate, String endDate, int women, int men, String status) {
        jdbcTemplate.update("""
                insert into trip_requests (guest_profile_id, start_date, end_date, women, men,
                    budget_per_person_won, notes, status, auto_close_at, created_at, updated_at)
                values (?, ?, ?, ?, ?, 300000, '', ?, current_timestamp, current_timestamp, current_timestamp)
                """, guestProfileId, startDate, endDate, women, men, status);
        return jdbcTemplate.queryForObject("select max(id) from trip_requests", Long.class);
    }

    private void insertZone(long requestId, long regionId, String startDate, String endDate, int visitOrder) {
        jdbcTemplate.update("""
                insert into trip_request_regions (trip_request_id, region_id, start_date, end_date,
                    visit_order, created_at)
                values (?, ?, ?, ?, ?, current_timestamp)
                """, requestId, regionId, startDate, endDate, visitOrder);
    }
}
