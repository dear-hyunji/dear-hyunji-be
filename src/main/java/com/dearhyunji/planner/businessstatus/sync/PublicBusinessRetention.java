package com.dearhyunji.planner.businessstatus.sync;

import java.time.LocalDate;

import com.dearhyunji.planner.businessstatus.domain.BusinessLicenseStatus;
import com.dearhyunji.planner.businessstatus.domain.PublicBusinessRecord;

/**
 * 적재할 사업장을 고른다. 인허가데이터는 폐업 사업장도 지우지 않아 대부분이 오래전 폐업이다(일반음식점 231만 건 중 164만 건).
 * 오래전 폐업한 곳은 카카오 지도에도 거의 없어 매칭에 쓰이지 않으므로, 폐업일이 보관 기간보다 오래된 행은 넣지 않는다.
 * 폐업일이 없는 폐업 행은 언제 닫았는지 몰라 남긴다.
 */
public final class PublicBusinessRetention {

    private PublicBusinessRetention() {
    }

    public static boolean keep(PublicBusinessRecord record, LocalDate today, int closedRetentionYears) {
        if (record.status() != BusinessLicenseStatus.CLOSED || record.closedDate() == null) {
            return true;
        }
        return !record.closedDate().isBefore(today.minusYears(closedRetentionYears));
    }
}
