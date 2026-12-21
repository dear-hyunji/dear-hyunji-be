package com.dearhyunji.auth.service;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.dearhyunji.auth.domain.Account;
import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.domain.OAuthIdentity;
import com.dearhyunji.auth.repository.AccountRepository;
import com.dearhyunji.auth.repository.OAuthIdentityRepository;

// 소셜 계정 → Account 찾기, 없으면 만들기. OAuth 로그인과 mock 로그인이 같이 쓴다.
@Service
public class AccountLinkService {

    private final AccountRepository accountRepository;
    private final OAuthIdentityRepository identityRepository;
    private final TransactionTemplate readTransaction;
    private final TransactionTemplate writeTransaction;
    private final Clock clock;

    public AccountLinkService(AccountRepository accountRepository,
            OAuthIdentityRepository identityRepository,
            PlatformTransactionManager transactionManager,
            Clock clock) {
        this.accountRepository = accountRepository;
        this.identityRepository = identityRepository;
        // 조회·생성을 각각 다른 트랜잭션으로: 생성이 UNIQUE에 걸려 롤백돼도 다시 조회할 수 있게.
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setReadOnly(true);
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    public long findOrCreateAccount(AuthProvider provider, String providerId) {
        if (providerId == null || providerId.isBlank()) {
            throw new IllegalArgumentException("providerId is required");
        }
        // 이미 연결된 계정이면 그대로 로그인.
        Long existing = findAccountId(provider, providerId);
        if (existing != null) {
            return existing;
        }
        try {
            return writeTransaction.execute(status -> createAccount(provider, providerId));
        } catch (DataIntegrityViolationException duplicated) {
            // 같은 사람이 첫 로그인을 동시에 두 번 하면 한쪽은 UNIQUE에 막힌다.
            // 막힌 쪽은 먼저 만들어진 계정을 다시 읽어서 같은 계정으로 로그인 → 계정 1개 보장(10건 동시 테스트).
            Long raced = findAccountId(provider, providerId);
            if (raced == null) {
                throw duplicated;
            }
            return raced;
        }
    }

    private Long findAccountId(AuthProvider provider, String providerId) {
        return readTransaction.execute(
                status -> identityRepository.findAccountId(provider, providerId).orElse(null));
    }

    private Long createAccount(AuthProvider provider, String providerId) {
        LocalDateTime now = LocalDateTime.now(clock);
        Account account = accountRepository.save(Account.create(now));
        // flush로 UNIQUE 위반을 여기서 바로 터뜨린다(커밋 때까지 미루지 않게).
        identityRepository.saveAndFlush(OAuthIdentity.link(account, provider, providerId, now));
        return account.getId();
    }
}
