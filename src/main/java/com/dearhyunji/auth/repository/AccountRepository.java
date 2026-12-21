package com.dearhyunji.auth.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dearhyunji.auth.domain.Account;

public interface AccountRepository extends JpaRepository<Account, Long> {

    boolean existsByIdAndWithdrawnAtIsNotNull(Long id);
}
