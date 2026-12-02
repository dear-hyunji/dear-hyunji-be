package com.dearhyunji.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.repository.OAuthIdentityRepository;

@ActiveProfiles("test")
@SpringBootTest
class AccountLinkServiceTest {

    @Autowired
    AccountLinkService accountLinkService;

    @Autowired
    OAuthIdentityRepository identityRepository;

    @Test
    void sameProviderIdReturnsSameAccount() {
        long first = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, "link-same");
        long second = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, "link-same");

        assertThat(second).isEqualTo(first);
    }

    @Test
    void sameProviderIdOnOtherProviderIsAnotherAccount() {
        long google = accountLinkService.findOrCreateAccount(AuthProvider.GOOGLE, "link-cross");
        long naver = accountLinkService.findOrCreateAccount(AuthProvider.NAVER, "link-cross");

        assertThat(naver).isNotEqualTo(google);
    }

    @Test
    void concurrentFirstLoginsCreateOneIdentity() throws Exception {
        int threads = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Long>> results = new ArrayList<>();
        Callable<Long> login = () -> {
            start.await();
            return accountLinkService.findOrCreateAccount(AuthProvider.NAVER, "link-race");
        };
        try {
            for (int i = 0; i < threads; i++) {
                results.add(executor.submit(login));
            }
            start.countDown();
            Set<Long> accountIds = new HashSet<>();
            for (Future<Long> result : results) {
                accountIds.add(result.get());
            }

            assertThat(accountIds).hasSize(1);
            assertThat(identityRepository.findAll().stream()
                    .filter(identity -> identity.getProviderId().equals("link-race"))
                    .count()).isEqualTo(1);
        } finally {
            executor.shutdownNow();
        }
    }
}
