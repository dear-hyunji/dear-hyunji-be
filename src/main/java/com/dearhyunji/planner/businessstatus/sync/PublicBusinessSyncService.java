package com.dearhyunji.planner.businessstatus.sync;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

import com.dearhyunji.planner.businessstatus.domain.PublicBusinessRecord;
import com.dearhyunji.planner.businessstatus.domain.PublicBusinessSource;

/**
 * 인허가데이터 일간 동기화 (ADR-0006 2절). 업종마다 "마지막 성공 시점 - overlapDays" 이후 갱신된 행만 API로 읽어 upsert한다.
 * 전국 초기 적재는 파일로 한다({@link PublicBusinessFileImporter}). 초기 적재를 하지 않은 업종은 API로 전국을 읽지 않도록 건너뛴다.
 * 한 업종이 실패해도 다른 업종은 계속하고, 실패한 업종은 기준 시점을 올리지 않아 다음 실행에서 다시 읽는다.
 */
@Service
@EnableConfigurationProperties(PublicBusinessSyncProperties.class)
public class PublicBusinessSyncService {

    private static final Logger log = LoggerFactory.getLogger(PublicBusinessSyncService.class);

    private final PublicBusinessSyncProperties properties;
    private final PublicBusinessApi api;
    private final PublicBusinessLicenseWriter writer;
    private final PublicBusinessSyncStateStore states;
    private final PublicBusinessRecordMapper mapper;
    private final Clock clock;

    public PublicBusinessSyncService(PublicBusinessSyncProperties properties, PublicBusinessApi api,
            PublicBusinessLicenseWriter writer, PublicBusinessSyncStateStore states, Clock clock) {
        this.properties = properties;
        this.api = api;
        this.writer = writer;
        this.states = states;
        this.mapper = new PublicBusinessRecordMapper(new TmCoordinateConverter());
        this.clock = clock;
    }

    public List<SourceResult> syncAll() {
        if (!properties.hasServiceKey()) {
            log.warn("PUBLIC_DATA_SERVICE_KEY가 없어 인허가데이터 동기화를 건너뜀. 매칭은 적재된 데이터만 씀");
            return List.of();
        }
        List<SourceResult> results = new ArrayList<>();
        for (PublicBusinessSource source : PublicBusinessSource.values()) {
            results.add(sync(source));
        }
        return results;
    }

    SourceResult sync(PublicBusinessSource source) {
        String path = properties.path(source);
        if (path.isEmpty()) {
            log.warn("인허가데이터 동기화 건너뜀: {} API 경로 설정 없음", source.value());
            return SourceResult.skipped(source, "API 경로 설정 없음");
        }
        Optional<LocalDateTime> point = states.lastSuccessPoint(source);
        if (point.isEmpty()) {
            log.warn("인허가데이터 동기화 건너뜀: {} 초기 적재(파일) 기록 없음", source.value());
            return SourceResult.skipped(source, "초기 적재 기록 없음");
        }
        LocalDateTime startedAt = now();
        LocalDateTime since = point.get().minusDays(properties.overlapDays());
        try {
            WriteTotals totals = readAll(source, path, since);
            states.markSuccess(source, startedAt, now());
            log.info("인허가데이터 동기화 {} since={} pages={} read={} kept={} inserted={} updated={}", source.value(),
                    since, totals.pages, totals.read, totals.kept, totals.result.inserted(), totals.result.updated());
            return new SourceResult(source, Outcome.SYNCED, totals.result, "");
        } catch (RuntimeException failed) {
            String message = failed instanceof PublicBusinessApiException
                    ? failed.getMessage()
                    : failed.getClass().getSimpleName() + ": " + failed.getMessage();
            states.markFailure(source, now(), message);
            log.warn("인허가데이터 동기화 실패 {}: {}", source.value(), message);
            return new SourceResult(source, Outcome.FAILED, PublicBusinessLicenseWriter.Result.EMPTY, message);
        }
    }

    private WriteTotals readAll(PublicBusinessSource source, String path, LocalDateTime since) {
        WriteTotals totals = new WriteTotals();
        int pageSize = properties.pageSize();
        for (int pageNo = 1; ; pageNo++) {
            if (pageNo > properties.maxPagesPerSource()) {
                throw new PublicBusinessApiException(source.value() + " 페이지 한도 초과(" + properties.maxPagesPerSource()
                        + "). 기준 시점을 올리지 않음");
            }
            PublicBusinessApi.Page page = api.fetch(source, path, pageNo, pageSize, since);
            totals.pages++;
            totals.read += page.items().size();
            List<PublicBusinessRecord> records = page.items().stream()
                    .map(mapper::map)
                    .flatMap(Optional::stream)
                    .filter(record -> PublicBusinessRetention.keep(record, now().toLocalDate(),
                            properties.closedRetentionYears()))
                    .toList();
            totals.kept += records.size();
            totals.result = totals.result.plus(writer.upsert(source, records, now()));
            if (page.items().isEmpty() || (long) pageNo * pageSize >= page.totalCount()) {
                return totals;
            }
        }
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }

    private static final class WriteTotals {
        int pages;
        int read;
        int kept;
        PublicBusinessLicenseWriter.Result result = PublicBusinessLicenseWriter.Result.EMPTY;
    }

    public enum Outcome {
        SYNCED, SKIPPED, FAILED
    }

    public record SourceResult(PublicBusinessSource source, Outcome outcome, PublicBusinessLicenseWriter.Result written,
            String message) {

        static SourceResult skipped(PublicBusinessSource source, String reason) {
            return new SourceResult(source, Outcome.SKIPPED, PublicBusinessLicenseWriter.Result.EMPTY, reason);
        }
    }
}
