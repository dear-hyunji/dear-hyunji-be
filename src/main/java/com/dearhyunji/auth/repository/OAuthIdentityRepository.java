package com.dearhyunji.auth.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.auth.domain.AuthProvider;
import com.dearhyunji.auth.domain.OAuthIdentity;

public interface OAuthIdentityRepository extends JpaRepository<OAuthIdentity, Long> {

    Optional<OAuthIdentity> findFirstByAccount_IdOrderByIdAsc(Long accountId);

    // 탈퇴하면 소셜 연결을 끊는다. 같은 구글·네이버 계정으로 다시 오면 새 계정으로 가입된다.
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from OAuthIdentity i where i.account.id = :accountId")
    int deleteByAccountId(@Param("accountId") Long accountId);

    // 로그인마다 부르니까 엔티티 대신 account_id만 바로 꺼낸다.
    @Query("""
            select i.account.id
            from OAuthIdentity i
            where i.provider = :provider and i.providerId = :providerId
            """)
    Optional<Long> findAccountId(@Param("provider") AuthProvider provider,
            @Param("providerId") String providerId);
}
