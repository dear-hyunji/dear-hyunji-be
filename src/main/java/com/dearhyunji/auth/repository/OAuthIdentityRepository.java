package com.dearhyunji.auth.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.domain.OAuthIdentity;

public interface OAuthIdentityRepository extends JpaRepository<OAuthIdentity, Long> {

    Optional<OAuthIdentity> findFirstByAccount_IdOrderByIdAsc(Long accountId);

    // 로그인마다 부르니까 엔티티 대신 account_id만 바로 꺼낸다.
    @Query("""
            select i.account.id
            from OAuthIdentity i
            where i.provider = :provider and i.providerId = :providerId
            """)
    Optional<Long> findAccountId(@Param("provider") AuthProvider provider,
            @Param("providerId") String providerId);
}
