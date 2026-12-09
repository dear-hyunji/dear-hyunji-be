package com.dearhyunji.planner.library.service.port;

/**
 * 영업 상태 확인 결과. VERIFIED_OPEN일 때만 매칭된 인허가 행(source, 관리번호)을 함께 돌려준다.
 */
public record BusinessVerification(Result result, String publicDataSource, String publicDataId) {

    public enum Result {
        /** 영업 중인 사업장과 매칭됨 → PUBLIC_DATA_VERIFIED */
        VERIFIED_OPEN,
        /** 대상 업종 아님·후보 없음·상호 불일치 → KAKAO_ONLY */
        NO_MATCH,
        /** 판단 불가(휴업·취소 등 섞임, 영업 후보 여럿) → KAKAO_ONLY */
        AMBIGUOUS,
        /** 강한 일치가 모두 폐업 → 신규 등록 422 PLACE_CLOSED */
        CLOSED,
        /** 적재 데이터 조회 실패 → KAKAO_ONLY, 확인 시각을 남기지 않아 재검증 대상이 된다 */
        UNAVAILABLE
    }

    public BusinessVerification {
        if (result == Result.VERIFIED_OPEN && (publicDataSource == null || publicDataId == null)) {
            throw new IllegalArgumentException("VERIFIED_OPEN requires the matched source and id");
        }
        if (result != Result.VERIFIED_OPEN) {
            publicDataSource = null;
            publicDataId = null;
        }
    }

    public static BusinessVerification of(Result result) {
        return new BusinessVerification(result, null, null);
    }

    public static BusinessVerification verifiedOpen(String source, String managementNo) {
        return new BusinessVerification(Result.VERIFIED_OPEN, source, managementNo);
    }
}
