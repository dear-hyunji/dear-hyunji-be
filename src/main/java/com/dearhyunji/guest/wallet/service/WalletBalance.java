package com.dearhyunji.guest.wallet.service;

public record WalletBalance(long paid, long bonus) {

    public long total() {
        return paid + bonus;
    }
}
