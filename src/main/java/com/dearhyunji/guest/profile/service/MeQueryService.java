package com.dearhyunji.guest.profile.service;

import org.springframework.stereotype.Service;

import com.dearhyunji.guest.profile.dto.MeResponse;

@Service
public class MeQueryService {

    public MeResponse me(Long accountId) {
        if (accountId == null) {
            return MeResponse.anonymous();
        }
        // GuestProfile이 아직 없어서 로그인 = 설정 전. 프로필 설정 PR에서 실제 조회로 바뀐다.
        return MeResponse.beforeSetup();
    }
}
