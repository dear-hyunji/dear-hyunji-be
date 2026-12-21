package com.dearhyunji.guest.profile.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dearhyunji.guest.profile.domain.TermsAgreement;

public interface TermsAgreementRepository extends JpaRepository<TermsAgreement, Long> {

    List<TermsAgreement> findByAccountId(Long accountId);
}
