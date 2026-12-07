package com.dearhyunji.guest.payment.gateway;

public interface PaymentGateway {

    PaymentApproval approve(String orderId, long amountWon);

    PaymentApproval inquire(String orderId);
}
