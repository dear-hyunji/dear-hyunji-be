package com.dearhyunji.planner.businessstatus.sync;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import com.dearhyunji.planner.businessstatus.domain.PublicBusinessRecord;
import com.dearhyunji.planner.businessstatus.domain.PublicBusinessSource;
import com.dearhyunji.planner.businessstatus.matching.BusinessNames;
import com.dearhyunji.planner.businessstatus.matching.RoadAddresses;

/**
 * public_business_licenses에 (source, management_no) 기준으로 넣거나 고친다.
 * 원천 갱신 시점(source_updated_at)이 저장된 값보다 새로울 때만 덮어써서, 파일 초기 적재와 API 동기화가 겹치거나
 * 순서가 섞여도 옛 값이 새 값을 덮지 않는다. 수백만 행을 넣을 수 있어 JPA 대신 JDBC 일괄 쓰기를 쓰고,
 * 묶음마다 따로 커밋한다(중간에 멈춰도 다시 돌리면 이어진다).
 */
@Component
public class PublicBusinessLicenseWriter {

    public static final int BATCH_SIZE = 1_000;

    // V20261209090000__create_public_business_licenses.sql 컬럼 길이
    private static final int MAX_MANAGEMENT_NO = 100;
    private static final int MAX_LOCAL_GOVERNMENT_CODE = 10;
    private static final int MAX_NAME = 200;
    private static final int MAX_ADDRESS = 300;
    private static final int MAX_NORMALIZED_ROAD = 200;
    private static final int MAX_STATUS_CODE = 10;

    private static final String INSERT = """
            insert into public_business_licenses
                (source, management_no, local_government_code, business_name, normalized_name, road_address,
                 normalized_road_address, jibun_address, status, status_code, closed_date, latitude, longitude,
                 source_updated_at, synced_at)
            values
                (:source, :managementNo, :localGovernmentCode, :businessName, :normalizedName, :roadAddress,
                 :normalizedRoadAddress, :jibunAddress, :status, :statusCode, :closedDate, :latitude, :longitude,
                 :sourceUpdatedAt, :syncedAt)
            """;

    private static final String UPDATE = """
            update public_business_licenses
            set local_government_code = :localGovernmentCode, business_name = :businessName,
                normalized_name = :normalizedName, road_address = :roadAddress,
                normalized_road_address = :normalizedRoadAddress, jibun_address = :jibunAddress, status = :status,
                status_code = :statusCode, closed_date = :closedDate, latitude = :latitude, longitude = :longitude,
                source_updated_at = :sourceUpdatedAt, synced_at = :syncedAt
            where source = :source and management_no = :managementNo and source_updated_at < :sourceUpdatedAt
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public PublicBusinessLicenseWriter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** BATCH_SIZE씩 나눠 쓴다. */
    public Result upsert(PublicBusinessSource source, List<PublicBusinessRecord> records, LocalDateTime now) {
        Result total = Result.EMPTY;
        for (int from = 0; from < records.size(); from += BATCH_SIZE) {
            List<PublicBusinessRecord> batch = records.subList(from, Math.min(records.size(), from + BATCH_SIZE));
            total = total.plus(upsertBatch(source, batch, now));
        }
        return total;
    }

    private Result upsertBatch(PublicBusinessSource source, List<PublicBusinessRecord> records, LocalDateTime now) {
        try {
            return write(source, records, now);
        } catch (DuplicateKeyException concurrentInsert) {
            // 다른 적재(파일 적재와 일간 동기화)가 같은 행을 먼저 넣었다. 다시 읽으면 고칠 행이 된다.
            return write(source, records, now);
        }
    }

    private Result write(PublicBusinessSource source, List<PublicBusinessRecord> records, LocalDateTime now) {
        // 같은 묶음에 같은 관리번호가 여러 번 오면 가장 새 값만 쓴다.
        Map<String, PublicBusinessRecord> latest = new LinkedHashMap<>();
        for (PublicBusinessRecord record : records) {
            String key = truncate(record.managementNo(), MAX_MANAGEMENT_NO);
            latest.merge(key, record,
                    (old, incoming) -> incoming.sourceUpdatedAt().isAfter(old.sourceUpdatedAt()) ? incoming : old);
        }
        Map<String, LocalDateTime> existing = existing(source, latest.keySet());

        List<MapSqlParameterSource> inserts = new ArrayList<>();
        List<MapSqlParameterSource> updates = new ArrayList<>();
        int unchanged = 0;
        for (Map.Entry<String, PublicBusinessRecord> entry : latest.entrySet()) {
            LocalDateTime stored = existing.get(entry.getKey());
            PublicBusinessRecord record = entry.getValue();
            if (stored == null) {
                inserts.add(parameters(source, entry.getKey(), record, now));
            } else if (record.sourceUpdatedAt().isAfter(stored)) {
                updates.add(parameters(source, entry.getKey(), record, now));
            } else {
                unchanged++;
            }
        }
        if (!inserts.isEmpty()) {
            jdbc.batchUpdate(INSERT, inserts.toArray(MapSqlParameterSource[]::new));
        }
        if (!updates.isEmpty()) {
            jdbc.batchUpdate(UPDATE, updates.toArray(MapSqlParameterSource[]::new));
        }
        return new Result(inserts.size(), updates.size(), unchanged + (records.size() - latest.size()));
    }

    private Map<String, LocalDateTime> existing(PublicBusinessSource source, Collection<String> keys) {
        Map<String, LocalDateTime> stored = new HashMap<>();
        if (keys.isEmpty()) {
            return stored;
        }
        jdbc.query("""
                select management_no, source_updated_at from public_business_licenses
                where source = :source and management_no in (:keys)
                """,
                new MapSqlParameterSource().addValue("source", source.value()).addValue("keys", keys),
                row -> {
                    stored.put(row.getString("management_no"), row.getTimestamp("source_updated_at").toLocalDateTime());
                });
        return stored;
    }

    private static MapSqlParameterSource parameters(PublicBusinessSource source, String managementNo,
            PublicBusinessRecord record, LocalDateTime now) {
        String roadAddress = truncate(record.roadAddress(), MAX_ADDRESS);
        return new MapSqlParameterSource()
                .addValue("source", source.value())
                .addValue("managementNo", managementNo)
                .addValue("localGovernmentCode", truncate(record.localGovernmentCode(), MAX_LOCAL_GOVERNMENT_CODE))
                .addValue("businessName", truncate(record.businessName(), MAX_NAME))
                .addValue("normalizedName", truncate(BusinessNames.normalize(record.businessName()), MAX_NAME))
                .addValue("roadAddress", roadAddress)
                .addValue("normalizedRoadAddress",
                        truncate(RoadAddresses.normalize(record.roadAddress()), MAX_NORMALIZED_ROAD))
                .addValue("jibunAddress", truncate(record.jibunAddress(), MAX_ADDRESS))
                .addValue("status", record.status().name())
                .addValue("statusCode", truncate(record.statusCode(), MAX_STATUS_CODE))
                .addValue("closedDate", record.closedDate() == null ? null : Date.valueOf(record.closedDate()))
                .addValue("latitude", record.latitude())
                .addValue("longitude", record.longitude())
                .addValue("sourceUpdatedAt", Timestamp.valueOf(record.sourceUpdatedAt()))
                .addValue("syncedAt", Timestamp.valueOf(now));
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    /**
     * @param inserted  새로 넣은 행
     * @param updated   더 새로운 원천 값으로 고친 행
     * @param unchanged 저장된 값이 같거나 더 새로워 건너뛴 행(같은 묶음의 중복 포함)
     */
    public record Result(int inserted, int updated, int unchanged) {

        static final Result EMPTY = new Result(0, 0, 0);

        Result plus(Result other) {
            return new Result(inserted + other.inserted, updated + other.updated, unchanged + other.unchanged);
        }
    }
}
