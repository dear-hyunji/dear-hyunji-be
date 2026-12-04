package com.dearhyunji.guest.payment.gateway;

import org.springframework.stereotype.Component;

@Component
public class FakePaymentGateway implements PaymentGateway {

    @Override
    public PaymentApproval approve(String orderId, long amountWon) {
        return PaymentApproval.approved("fake_" + orderId, amountWon);
    }
}
