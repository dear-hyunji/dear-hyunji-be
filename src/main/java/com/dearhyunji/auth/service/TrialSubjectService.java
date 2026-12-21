package com.dearhyunji.auth.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.auth.domain.OAuthIdentity;
import com.dearhyunji.auth.repository.OAuthIdentityRepository;
import com.dearhyunji.auth.service.port.TrialSubjectReader;
import com.dearhyunji.common.exception.ApiException;
import com.dearhyunji.common.exception.CommonErrorCode;

@Service
public class TrialSubjectService implements TrialSubjectReader {

    private final OAuthIdentityRepository identityRepository;
    private final String pepper;

    public TrialSubjectService(OAuthIdentityRepository identityRepository,
            @Value("${app.auth.trial-subject-pepper}") String pepper) {
        this.identityRepository = identityRepository;
        if (pepper == null || pepper.isBlank()) {
            throw new IllegalArgumentException("trial subject pepper must not be blank");
        }
        this.pepper = pepper;
    }

    @Override
    @Transactional(readOnly = true)
    public String getTrialSubjectKey(long accountId) {
        OAuthIdentity identity = identityRepository.findFirstByAccount_IdOrderByIdAsc(accountId)
                .orElseThrow(() -> new ApiException(CommonErrorCode.NOT_FOUND));
        String source = identity.getProvider().name() + ':' + identity.getProviderId() + pepper;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(source.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }
}
