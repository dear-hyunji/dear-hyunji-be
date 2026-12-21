package com.dearhyunji.planner.businessstatus.sync;

import java.net.URI;
import java.time.Duration;
import java.util.EnumMap;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.dearhyunji.planner.businessstatus.domain.PublicBusinessSource;

/**
 * 인허가데이터 적재·동기화 설정 (ADR-0006 2절, 2026-12-21 보완).
 *
 * @param serviceKey           공공데이터포털 일반 인증키(Decoding). 비어 있으면 일간 동기화를 건너뛴다
 * @param baseUrl              API 기본 주소
 * @param paths                업종별 API 경로(예 general_restaurants). 비어 있는 업종은 동기화하지 않는다
 * @param pageSize             한 페이지 건수(API 최대 100)
 * @param overlapDays          일간 동기화가 마지막 성공 시점보다 앞당겨 다시 읽는 날 수(원천 반영이 약 2일 늦음)
 * @param maxPagesPerSource    한 번 동기화에서 업종마다 읽을 최대 페이지 수(하루 호출 한도 보호)
 * @param closedRetentionYears 폐업일이 이보다 오래된 사업장은 적재하지 않는다(카카오에도 거의 남아 있지 않음)
 */
@ConfigurationProperties(prefix = "app.public-business.sync")
public record PublicBusinessSyncProperties(
        String serviceKey,
        URI baseUrl,
        Map<PublicBusinessSource, String> paths,
        int pageSize,
        int overlapDays,
        int maxPagesPerSource,
        int closedRetentionYears,
        Duration connectTimeout,
        Duration readTimeout
) {

    public PublicBusinessSyncProperties {
        serviceKey = serviceKey == null ? "" : serviceKey.strip();
        baseUrl = baseUrl == null ? URI.create("https://apis.data.go.kr/1741000") : baseUrl;
        paths = paths == null || paths.isEmpty() ? Map.of() : new EnumMap<>(paths);
        pageSize = pageSize <= 0 ? 100 : Math.min(pageSize, 100);
        overlapDays = overlapDays <= 0 ? 3 : overlapDays;
        maxPagesPerSource = maxPagesPerSource <= 0 ? 2_000 : maxPagesPerSource;
        closedRetentionYears = closedRetentionYears <= 0 ? 3 : closedRetentionYears;
        connectTimeout = connectTimeout == null ? Duration.ofSeconds(5) : connectTimeout;
        // 100건 한 페이지에 약 40초 걸린다(ADR-0006 실제 호출).
        readTimeout = readTimeout == null ? Duration.ofSeconds(120) : readTimeout;
    }

    public boolean hasServiceKey() {
        return !serviceKey.isEmpty();
    }

    public String path(PublicBusinessSource source) {
        String path = paths.get(source);
        return path == null ? "" : path.strip();
    }
}
