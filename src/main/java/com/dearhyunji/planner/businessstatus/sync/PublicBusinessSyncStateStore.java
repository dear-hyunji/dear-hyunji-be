package com.dearhyunji.planner.businessstatus.sync;

import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.dearhyunji.planner.businessstatus.domain.PublicBusinessSource;

/**
 * 업종별 동기화 상태(public_business_sync_states). last_success_point는 다음 일간 동기화가 이어 읽을 기준 시점이다.
 * 실패하면 기준 시점을 올리지 않아 다음 실행에서 다시 읽는다.
 */
@Component
public class PublicBusinessSyncStateStore {

    private static final int MAX_ERROR = 500;

    private final JdbcTemplate jdbc;

    public PublicBusinessSyncStateStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<LocalDateTime> lastSuccessPoint(PublicBusinessSource source) {
        List<Timestamp> points = jdbc.queryForList(
                "select last_success_point from public_business_sync_states where source = ?",
                Timestamp.class, source.value());
        return points.stream().filter(java.util.Objects::nonNull).findFirst().map(Timestamp::toLocalDateTime);
    }

    public void markSuccess(PublicBusinessSource source, LocalDateTime point, LocalDateTime runAt) {
        save(source, point, runAt, null);
    }

    /** 파일 초기 적재 뒤 기준 시점을 파일의 가장 늦은 갱신 시점으로 맞춘다. 이미 더 늦은 시점이면 그대로 둔다. */
    public void advanceTo(PublicBusinessSource source, LocalDateTime point, LocalDateTime runAt) {
        Optional<LocalDateTime> current = lastSuccessPoint(source);
        if (current.isPresent() && !current.get().isBefore(point)) {
            return;
        }
        save(source, point, runAt, null);
    }

    public void markFailure(PublicBusinessSource source, LocalDateTime runAt, String error) {
        String message = error == null ? "unknown" : error;
        message = message.length() <= MAX_ERROR ? message : message.substring(0, MAX_ERROR);
        int updated = jdbc.update(
                "update public_business_sync_states set last_run_at = ?, last_error = ? where source = ?",
                Timestamp.valueOf(runAt), message, source.value());
        if (updated == 0) {
            jdbc.update("""
                    insert into public_business_sync_states (source, last_success_point, last_run_at, last_error)
                    values (?, null, ?, ?)
                    """, source.value(), Timestamp.valueOf(runAt), message);
        }
    }

    private void save(PublicBusinessSource source, LocalDateTime point, LocalDateTime runAt, String error) {
        int updated = jdbc.update("""
                update public_business_sync_states set last_success_point = ?, last_run_at = ?, last_error = ?
                where source = ?
                """, Timestamp.valueOf(point), Timestamp.valueOf(runAt), error, source.value());
        if (updated == 0) {
            jdbc.update("""
                    insert into public_business_sync_states (source, last_success_point, last_run_at, last_error)
                    values (?, ?, ?, ?)
                    """, source.value(), Timestamp.valueOf(point), Timestamp.valueOf(runAt), error);
        }
    }
}
