package com.dearhyunji.guest.payment.gateway;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

@Component
public class FakePaymentGateway implements PaymentGateway {

    private final Map<String, PaymentApproval> approvals = new ConcurrentHashMap<>();

    @Override
    public PaymentApproval approve(String orderId, long amountWon) {
        return approvals.computeIfAbsent(orderId, id -> PaymentApproval.approved("fake_" + id, amountWon));
    }

    @Override
    public PaymentApproval inquire(String orderId) {
        return approvals.getOrDefault(orderId, PaymentApproval.rejected());
    }
}
