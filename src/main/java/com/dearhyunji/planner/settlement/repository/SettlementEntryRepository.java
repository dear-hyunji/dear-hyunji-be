package com.dearhyunji.planner.settlement.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.planner.settlement.domain.SettlementEntry;

public interface SettlementEntryRepository extends JpaRepository<SettlementEntry, Long> {

    @Query("select e.sourceEntryId from SettlementEntry e where e.sourceEntryId in :ids")
    List<Long> findSettledSourceIds(@Param("ids") Collection<Long> sourceEntryIds);

    /** 날짜·요금제·수수료율별 합계. 열람 수는 되돌림만큼 뺀다. 최근 날짜부터. */
    @Query("""
            select new com.dearhyunji.planner.settlement.repository.SettlementDayRow(
                e.settlementDate, e.planAtUnlock, e.feeRateBps,
                sum(case when e.entryType = com.dearhyunji.guest.proposal.service.port.SettlementEntryType.UNLOCK
                    then 1L else -1L end),
                sum(e.grossRevenueWon), sum(e.feeWon), sum(e.payoutWon))
            from SettlementEntry e
            where e.plannerId = :plannerId and e.settlementMonth = :month
            group by e.settlementDate, e.planAtUnlock, e.feeRateBps
            order by e.settlementDate desc, e.feeRateBps desc
            """)
    List<SettlementDayRow> sumByDay(@Param("plannerId") long plannerId, @Param("month") String month);

    @Query("""
            select distinct e.settlementMonth from SettlementEntry e
            where e.plannerId = :plannerId
            order by e.settlementMonth desc
            """)
    List<String> findMonths(@Param("plannerId") long plannerId);
}
