package com.dearhyunji.planner.businessstatus.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import com.dearhyunji.planner.businessstatus.matching.MatchingDistances;
import com.dearhyunji.planner.businessstatus.repository.PublicBusinessLicenseRepository;
import com.dearhyunji.planner.library.client.KakaoPlaceSnapshot;
import com.dearhyunji.planner.library.domain.PlaceCategory;
import com.dearhyunji.planner.library.service.port.BusinessVerification.Result;

class PublicDataBusinessStatusVerifierTest {

    private final PublicBusinessLicenseRepository repository = mock(PublicBusinessLicenseRepository.class);
    private final PublicDataBusinessStatusVerifier verifier =
            new PublicDataBusinessStatusVerifier(repository, new MatchingDistances(30, 50, 100));

    @Test
    void 조회가_실패하면_예외_대신_UNAVAILABLE로_등록을_막지_않는다() {
        given(repository.findCandidates(any(), any(), any(), any(), any(), any()))
                .willThrow(new DataAccessResourceFailureException("db down"));

        assertThat(verifier.verify(place(PlaceCategory.CAFE)).result()).isEqualTo(Result.UNAVAILABLE);
    }

    @Test
    void 볼거리는_적재_테이블을_읽지_않고_NO_MATCH() {
        assertThat(verifier.verify(place(PlaceCategory.ATTRACTION)).result()).isEqualTo(Result.NO_MATCH);
        verifyNoInteractions(repository);
    }

    private static KakaoPlaceSnapshot place(PlaceCategory category) {
        return new KakaoPlaceSnapshot("k1", "카페", category, "음식점 > 카페", null, "강원 강릉시 지번 1",
                "강원 강릉시 창해로 1", new BigDecimal("128.90000000"), new BigDecimal("37.75000000"),
                "https://place.map.kakao.com/1");
    }
}
