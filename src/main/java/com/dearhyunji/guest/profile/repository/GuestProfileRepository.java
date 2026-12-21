package com.dearhyunji.guest.profile.repository;

import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.dearhyunji.guest.profile.domain.GuestProfile;

public interface GuestProfileRepository extends JpaRepository<GuestProfile, Long> {

    Optional<GuestProfile> findByAccountId(Long accountId);

    boolean existsByAccountId(Long accountId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from GuestProfile p where p.accountId = :accountId")
    Optional<GuestProfile> findForUpdateByAccountId(@Param("accountId") Long accountId);
}
