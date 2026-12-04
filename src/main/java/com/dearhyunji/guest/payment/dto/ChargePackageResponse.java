package com.dearhyunji.guest.payment.dto;

import com.dearhyunji.guest.payment.domain.ChargePackage;

public record ChargePackageResponse(String id, long stamps, long bonus, long priceWon) {

    public static ChargePackageResponse from(ChargePackage chargePackage) {
        return new ChargePackageResponse(
                String.valueOf(chargePackage.getId()),
                chargePackage.getStamps(),
                chargePackage.getBonusStamps(),
                chargePackage.getPriceWon());
    }
}
