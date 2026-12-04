package com.dearhyunji.guest.payment.gateway;

public record PaymentApproval(boolean approved, String pgPaymentKey, long approvedAmountWon) {

    public static PaymentApproval approved(String pgPaymentKey, long approvedAmountWon) {
        return new PaymentApproval(true, pgPaymentKey, approvedAmountWon);
    }

    public static PaymentApproval rejected() {
        return new PaymentApproval(false, null, 0);
    }
}
