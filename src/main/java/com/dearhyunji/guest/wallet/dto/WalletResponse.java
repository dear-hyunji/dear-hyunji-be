package com.dearhyunji.guest.wallet.dto;

import com.dearhyunji.guest.wallet.service.WalletBalance;

public record WalletResponse(long paid, long bonus) {

    public static WalletResponse from(WalletBalance balance) {
        return new WalletResponse(balance.paid(), balance.bonus());
    }
}
