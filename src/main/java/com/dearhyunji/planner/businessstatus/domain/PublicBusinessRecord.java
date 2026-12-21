package com.dearhyunji.planner.businessstatus.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** 인허가 API 응답 한 건을 적재용으로 정리한 값. 좌표는 이미 WGS84로 바뀐 값이다. */
public record PublicBusinessRecord(
        String managementNo,
        String localGovernmentCode,
        String businessName,
        String roadAddress,
        String jibunAddress,
        BusinessLicenseStatus status,
        String statusCode,
        LocalDate closedDate,
        BigDecimal latitude,
        BigDecimal longitude,
        LocalDateTime sourceUpdatedAt
) {
}
