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
        this.readTransaction = new TransactionTemplate(transactionManager);
        this.readTransaction.setReadOnly(true);
        this.writeTransaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    public long findOrCreateAccount(AuthProvider provider, String providerId) {
        if (providerId == null || providerId.isBlank()) {
            throw new IllegalArgumentException("providerId is required");
        }
        Long existing = findAccountId(provider, providerId);
        if (existing != null) {
            return existing;
        }
        try {
            return writeTransaction.execute(status -> createAccount(provider, providerId));
        } catch (DataIntegrityViolationException duplicated) {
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
        identityRepository.saveAndFlush(OAuthIdentity.link(account, provider, providerId, now));
        return account.getId();
    }
}
