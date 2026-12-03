package com.dearhyunji.guest.wallet.service;

// 차감 결과. 열람 쪽(Unlock)이 원장 ID·재원별 사용량을 스냅샷으로 저장할 때 쓴다.
public record SpendResult(long ledgerEntryId, long paidSpent, long bonusSpent, WalletBalance balanceAfter) {
}
