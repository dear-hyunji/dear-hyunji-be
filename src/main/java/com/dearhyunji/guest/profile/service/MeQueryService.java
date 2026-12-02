package com.dearhyunji.guest.profile.service;

import org.springframework.stereotype.Service;

import com.dearhyunji.guest.profile.dto.MeResponse;

@Service
public class MeQueryService {

    public MeResponse me(Long accountId) {
        if (accountId == null) {
            return MeResponse.anonymous();
        }
        return MeResponse.beforeSetup();
    }
}
