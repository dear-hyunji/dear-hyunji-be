package com.dearhyunji.planner.settlement.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;
import com.dearhyunji.planner.settlement.domain.SettlementEntry;
import com.dearhyunji.planner.settlement.dto.SettlementResponse;
import com.dearhyunji.planner.settlement.repository.SettlementDayRow;
import com.dearhyunji.planner.settlement.repository.SettlementEntryRepository;

/** 저장된 정산 행만 읽는다. 오늘 열람은 다음 날 배치 뒤에 보인다. */
@Service
public class SettlementQueryService {

    private final SettlementEntryRepository repository;
    private final Clock clock;

    public SettlementQueryService(SettlementEntryRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    /** @param month YYYY-MM. 없으면 이번 달(Asia/Seoul). */
    @Transactional(readOnly = true)
    public SettlementResponse monthly(long plannerId, String month) {
        String target = month == null || month.isBlank() ? LocalDate.now(clock).format(SettlementEntry.MONTH)
                : parseMonth(month);
        List<SettlementResponse.Row> rows = repository.sumByDay(plannerId, target).stream()
                .map(SettlementQueryService::toRow)
                .toList();
        List<String> months = repository.findMonths(plannerId);
        if (months.isEmpty()) {
            months = List.of(LocalDate.now(clock).format(SettlementEntry.MONTH));
        }
        return new SettlementResponse(target, months,
                rows.stream().mapToLong(SettlementResponse.Row::revenueWon).sum(),
                rows.stream().mapToLong(SettlementResponse.Row::feeWon).sum(),
                rows.stream().mapToLong(SettlementResponse.Row::payoutWon).sum(),
                rows);
    }

    private static SettlementResponse.Row toRow(SettlementDayRow row) {
        return new SettlementResponse.Row(row.date().toString(), row.unlocks(), row.revenueWon(),
                row.feeRateBps() / 100.0, row.planAtUnlock().name(), row.feeWon(), row.payoutWon(), false);
    }

    private static String parseMonth(String month) {
        try {
            return YearMonth.parse(month).format(SettlementEntry.MONTH);
        } catch (DateTimeParseException invalid) {
            throw new ApiException(CommonErrorCode.BAD_REQUEST);
        }
    }
}
