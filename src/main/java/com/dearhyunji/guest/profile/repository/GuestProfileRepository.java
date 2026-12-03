package com.dearhyunji.guest.profile.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dearhyunji.guest.profile.domain.GuestProfile;

public interface GuestProfileRepository extends JpaRepository<GuestProfile, Long> {

    Optional<GuestProfile> findByAccountId(Long accountId);

    boolean existsByAccountId(Long accountId);
}
