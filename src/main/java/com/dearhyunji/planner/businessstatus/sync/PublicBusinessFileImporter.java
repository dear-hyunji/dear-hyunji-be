package com.dearhyunji.planner.businessstatus.sync;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.dearhyunji.planner.businessstatus.domain.PublicBusinessRecord;
import com.dearhyunji.planner.businessstatus.domain.PublicBusinessSource;

/**
 * 공공데이터포털에서 내려받은 업종별 전국 파일(CSV)로 초기 적재한다 (ADR-0006 2026-12-21 보완).
 * 열 이름이 API 필드명(MNG_NO 등)이든 예전 LOCALDATA 파일의 한글 열 이름이든 API 필드명으로 맞춰
 * API 동기화와 같은 매퍼·보관 기준·upsert를 쓴다. 끝나면 업종의 동기화 기준 시점을 파일의 가장 늦은 갱신 시점으로 맞춰
 * 일간 동기화가 그 뒤부터 이어 읽게 한다. dryRun이면 쓰지 않고 건수와 열 매핑만 알려 준다.
 */
@Service
public class PublicBusinessFileImporter {

    private static final Logger log = LoggerFactory.getLogger(PublicBusinessFileImporter.class);
    private static final int PROGRESS_EVERY = 100_000;
    private static final int MAX_SAMPLES = 5;
    private static final DateTimeFormatter API_DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 정규화한 열 이름 → API 필드명. 갱신 시점은 앞에 둔 이름을 먼저 쓴다. */
    private static final Map<String, String> ALIASES = new LinkedHashMap<>();
    private static final List<String> UPDATED_AT_ALIASES = List.of("dat_updt_pnt", "데이터갱신시점", "데이터갱신일자",
            "최종수정시점");

    static {
        alias("MNG_NO", "관리번호");
        alias("OPN_ATMY_GRP_CD", "개방자치단체코드");
        alias("BPLC_NM", "사업장명");
        alias("ROAD_NM_ADDR", "도로명전체주소", "도로명주소");
        alias("LOTNO_ADDR", "소재지전체주소", "지번주소");
        alias("SALS_STTS_CD", "영업상태구분코드", "영업상태코드");
        alias("SALS_STTS_NM", "영업상태명");
        alias("CLSBIZ_YMD", "폐업일자");
        alias("CRD_INFO_X", "좌표정보x", "좌표정보xepsg5174");
        alias("CRD_INFO_Y", "좌표정보y", "좌표정보yepsg5174");
    }

    private static final Pattern DIGITS_8 = Pattern.compile("^(\\d{4})(\\d{2})(\\d{2})$");
    private static final Pattern DIGITS_14 = Pattern.compile("^(\\d{4})(\\d{2})(\\d{2})(\\d{2})(\\d{2})(\\d{2})$");
    private static final Pattern DATE_PREFIX = Pattern.compile("^(\\d{4})[-./](\\d{2})[-./](\\d{2})(.*)$");

    private final PublicBusinessLicenseWriter writer;
    private final PublicBusinessSyncStateStore states;
    private final PublicBusinessSyncProperties properties;
    private final PublicBusinessRecordMapper mapper;
    private final Clock clock;

    public PublicBusinessFileImporter(PublicBusinessLicenseWriter writer, PublicBusinessSyncStateStore states,
            PublicBusinessSyncProperties properties, Clock clock) {
        this.writer = writer;
        this.states = states;
        this.properties = properties;
        this.mapper = new PublicBusinessRecordMapper(new TmCoordinateConverter());
        this.clock = clock;
    }

    private static void alias(String field, String... koreanNames) {
        ALIASES.put(field.toLowerCase(Locale.ROOT), field);
        for (String name : koreanNames) {
            ALIASES.put(name, field);
        }
    }

    public Result importFile(PublicBusinessSource source, Path file, Charset charset, boolean dryRun) {
        LocalDate today = LocalDate.now(clock);
        Counts counts = new Counts();
        List<PublicBusinessRecord> buffer = new ArrayList<>(PublicBusinessLicenseWriter.BATCH_SIZE);
        try (CsvRecordReader reader = CsvRecordReader.open(file, charset)) {
            List<String> header = reader.next();
            if (header == null) {
                throw new IllegalArgumentException(file + ": 빈 파일");
            }
            Map<Integer, String> columns = columns(header);
            log.info("인허가 파일 적재 {} {} 인코딩={} 열 매핑={}", source.value(), file.getFileName(), reader.charset(),
                    columns.values());
            for (List<String> row = reader.next(); row != null; row = reader.next()) {
                counts.rows++;
                Optional<PublicBusinessRecord> record = mapper.map(item(columns, row));
                if (record.isEmpty()) {
                    counts.invalid++;
                    if (counts.invalidSamples.size() < MAX_SAMPLES) {
                        counts.invalidSamples.add("행 " + (counts.rows + 1));
                    }
                    continue;
                }
                if (counts.maxUpdatedAt == null || record.get().sourceUpdatedAt().isAfter(counts.maxUpdatedAt)) {
                    counts.maxUpdatedAt = record.get().sourceUpdatedAt();
                }
                if (!PublicBusinessRetention.keep(record.get(), today, properties.closedRetentionYears())) {
                    counts.oldClosed++;
                    continue;
                }
                counts.kept++;
                if (!dryRun) {
                    buffer.add(record.get());
                    if (buffer.size() >= PublicBusinessLicenseWriter.BATCH_SIZE) {
                        counts.add(writer.upsert(source, buffer, now()));
                        buffer.clear();
                    }
                }
                if (counts.rows % PROGRESS_EVERY == 0) {
                    log.info("인허가 파일 적재 {} 진행 rows={} kept={}", source.value(), counts.rows, counts.kept);
                }
            }
        } catch (IOException failed) {
            throw new UncheckedIOException(file + " 읽기 실패", failed);
        }
        if (!buffer.isEmpty()) {
            counts.add(writer.upsert(source, buffer, now()));
        }
        if (!dryRun && counts.maxUpdatedAt != null) {
            states.advanceTo(source, counts.maxUpdatedAt, now());
        }
        Result result = counts.result(source, dryRun);
        log.info("인허가 파일 적재 끝 {}", result);
        return result;
    }

    /** 열 번호 → API 필드명. 필수 열(관리번호·사업장명·갱신 시점)이 없으면 찾은 열 이름과 함께 실패한다. */
    static Map<Integer, String> columns(List<String> header) {
        Map<Integer, String> columns = new LinkedHashMap<>();
        Map<String, Integer> updatedAtCandidates = new HashMap<>();
        for (int i = 0; i < header.size(); i++) {
            String name = normalizeHeader(header.get(i));
            String field = ALIASES.get(name);
            if (field != null && !columns.containsValue(field)) {
                columns.put(i, field);
            }
            if (UPDATED_AT_ALIASES.contains(name)) {
                updatedAtCandidates.putIfAbsent(name, i);
            }
        }
        UPDATED_AT_ALIASES.stream().filter(updatedAtCandidates::containsKey).findFirst()
                .ifPresent(name -> columns.put(updatedAtCandidates.get(name), "DAT_UPDT_PNT"));
        for (String required : List.of("MNG_NO", "BPLC_NM", "DAT_UPDT_PNT")) {
            if (!columns.containsValue(required)) {
                throw new IllegalArgumentException("필수 열 " + required + "를 찾지 못함. 파일 열: " + header);
            }
        }
        return columns;
    }

    static String normalizeHeader(String name) {
        return name.replace("\uFEFF", "").replaceAll("[\\s()]", "").toLowerCase(Locale.ROOT);
    }

    /** 한 행을 API 응답 item 모양으로. 날짜는 API 형식으로 맞추고, 개방자치단체코드 열이 없으면 관리번호 앞자리로 채운다. */
    static Map<String, String> item(Map<Integer, String> columns, List<String> row) {
        Map<String, String> item = new HashMap<>();
        columns.forEach((index, field) -> item.put(field, index < row.size() ? row.get(index).strip() : ""));
        item.computeIfPresent("CLSBIZ_YMD", (field, value) -> apiDate(value));
        item.computeIfPresent("DAT_UPDT_PNT", (field, value) -> apiDateTime(value));
        String localGovernmentCode = item.get("OPN_ATMY_GRP_CD");
        String managementNo = item.get("MNG_NO");
        if ((localGovernmentCode == null || localGovernmentCode.isBlank()) && managementNo != null
                && managementNo.contains("-")) {
            item.put("OPN_ATMY_GRP_CD", managementNo.substring(0, managementNo.indexOf('-')));
        }
        return item;
    }

    /** 20190101, 2019.01.01, 2019-01-01 00:00:00 → 2019-01-01. 알아볼 수 없으면 빈 값. */
    static String apiDate(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        Matcher digits = DIGITS_8.matcher(value);
        if (digits.matches()) {
            return digits.group(1) + "-" + digits.group(2) + "-" + digits.group(3);
        }
        Matcher prefix = DATE_PREFIX.matcher(value);
        return prefix.matches() ? prefix.group(1) + "-" + prefix.group(2) + "-" + prefix.group(3) : "";
    }

    /** 2019-09-09 23:08:00.0, 20190909230800, 2019-09-09 → yyyy-MM-dd HH:mm:ss. 알아볼 수 없으면 빈 값. */
    static String apiDateTime(String value) {
        if (value == null || value.isBlank()) {
            return "";
        }
        Matcher digits14 = DIGITS_14.matcher(value);
        if (digits14.matches()) {
            return digits14.group(1) + "-" + digits14.group(2) + "-" + digits14.group(3) + " "
                    + digits14.group(4) + ":" + digits14.group(5) + ":" + digits14.group(6);
        }
        String date = apiDate(value);
        if (date.isEmpty()) {
            return "";
        }
        Matcher prefix = DATE_PREFIX.matcher(value);
        String rest = prefix.matches() ? prefix.group(4).strip() : "";
        String time = rest.replaceAll("\\.\\d+$", "");
        if (time.matches("\\d{2}:\\d{2}:\\d{2}")) {
            return date + " " + time;
        }
        if (time.matches("\\d{2}:\\d{2}")) {
            return date + " " + time + ":00";
        }
        return time.isEmpty() ? date + " 00:00:00" : "";
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }

    private static final class Counts {
        long rows;
        long invalid;
        long oldClosed;
        long kept;
        long inserted;
        long updated;
        long unchanged;
        LocalDateTime maxUpdatedAt;
        final List<String> invalidSamples = new ArrayList<>();

        void add(PublicBusinessLicenseWriter.Result written) {
            inserted += written.inserted();
            updated += written.updated();
            unchanged += written.unchanged();
        }

        Result result(PublicBusinessSource source, boolean dryRun) {
            return new Result(source, dryRun, rows, invalid, oldClosed, kept, inserted, updated, unchanged,
                    maxUpdatedAt == null ? null : API_DATE_TIME.format(maxUpdatedAt), List.copyOf(invalidSamples));
        }
    }

    /**
     * @param invalid        관리번호·사업장명·갱신 시점 등을 읽지 못해 버린 행
     * @param oldClosed      보관 기간보다 오래전 폐업이라 넣지 않은 행
     * @param maxUpdatedAt   파일에서 가장 늦은 갱신 시점(일간 동기화 기준 시점이 됨)
     * @param invalidSamples 버린 행 번호 몇 개(파일 형식 확인용)
     */
    public record Result(PublicBusinessSource source, boolean dryRun, long rows, long invalid, long oldClosed,
            long kept, long inserted, long updated, long unchanged, String maxUpdatedAt, List<String> invalidSamples) {
    }
}
