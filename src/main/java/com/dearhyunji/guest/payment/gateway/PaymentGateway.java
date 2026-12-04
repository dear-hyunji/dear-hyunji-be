package com.dearhyunji.guest.payment.gateway;

public interface PaymentGateway {

    PaymentApproval approve(String orderId, long amountWon);
}
