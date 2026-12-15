package com.dearhyunji.support;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.guest.myplan.service.port.MyPlanSlot;
import com.dearhyunji.guest.myplan.service.port.MyPlanSlotReader;
import com.dearhyunji.planner.library.domain.PlaceCategory;

/** 홍정현 구현 전까지 쓰는 테스트용 구현. 구현이 들어오면 지운다. */
@Component
public class JdbcMyPlanSlotReader implements MyPlanSlotReader {

    private final JdbcTemplate jdbcTemplate;

    public JdbcMyPlanSlotReader(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<MyPlanSlot> getSubmittedSlots(Collection<Long> proposalIds) {
        List<MyPlanSlot> slots = new ArrayList<>();
        for (Long proposalId : proposalIds) {
            Integer submitted = jdbcTemplate.queryForObject(
                    "select count(*) from proposals where id = ? and status in ('SUBMITTED', 'LOCKED', 'EXPIRED')",
                    Integer.class, proposalId);
            if (submitted == null || submitted == 0) {
                throw new ApiException(CommonErrorCode.NOT_FOUND);
            }
            slots.addAll(jdbcTemplate.query("""
                            select id, proposal_id, visit_date, visit_time, category, blind, hint, name, latitude, longitude
                            from proposal_slots where proposal_id = ? order by day_no, sort_order
                            """,
                    (rs, row) -> new MyPlanSlot(rs.getLong("id"), rs.getLong("proposal_id"),
                            rs.getObject("visit_date", java.time.LocalDate.class), rs.getString("visit_time"),
                            PlaceCategory.valueOf(rs.getString("category")), rs.getBoolean("blind"),
                            rs.getString("hint"), rs.getString("name"), rs.getBigDecimal("latitude"),
                            rs.getBigDecimal("longitude")),
                    proposalId));
        }
        return slots;
    }
}
