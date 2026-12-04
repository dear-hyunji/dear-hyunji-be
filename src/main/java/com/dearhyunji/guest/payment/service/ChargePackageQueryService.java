package com.dearhyunji.guest.payment.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.guest.payment.dto.ChargePackageResponse;
import com.dearhyunji.guest.payment.repository.ChargePackageRepository;

@Service
public class ChargePackageQueryService {

    private final ChargePackageRepository chargePackageRepository;

    public ChargePackageQueryService(ChargePackageRepository chargePackageRepository) {
        this.chargePackageRepository = chargePackageRepository;
    }

    @Transactional(readOnly = true)
    public List<ChargePackageResponse> activePackages() {
        return chargePackageRepository.findAllByActiveTrueOrderByDisplayOrderAscIdAsc().stream()
                .map(ChargePackageResponse::from)
                .toList();
    }
}
