package com.dearhyunji.guest.payment.dto;

import com.dearhyunji.guest.payment.domain.PaymentStatus;
import com.dearhyunji.guest.wallet.dto.WalletResponse;

public record PaymentResponse(String paymentId, PaymentStatus status, WalletResponse wallet) {
}
