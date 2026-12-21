package com.dearhyunji.planner.settlement.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.planner.settlement.domain.SettlementRun;

public interface SettlementRunRepository extends JpaRepository<SettlementRun, LocalDate> {

    @Query("""
            select r.settlementDate from SettlementRun r
            where r.settlementDate between :from and :to
            """)
    List<LocalDate> findCompletedDates(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
