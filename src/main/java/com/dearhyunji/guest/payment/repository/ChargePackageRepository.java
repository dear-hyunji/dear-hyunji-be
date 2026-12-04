package com.dearhyunji.guest.payment.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.dearhyunji.guest.payment.domain.ChargePackage;

public interface ChargePackageRepository extends JpaRepository<ChargePackage, Long> {

    List<ChargePackage> findAllByActiveTrueOrderByDisplayOrderAscIdAsc();

    Optional<ChargePackage> findByIdAndActiveTrue(Long id);
}
