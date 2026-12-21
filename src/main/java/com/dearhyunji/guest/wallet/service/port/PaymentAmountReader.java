package com.dearhyunji.guest.wallet.service.port;

import java.util.Collection;
import java.util.Map;

public interface PaymentAmountReader {

    Map<Long, Long> getAmountsWon(Collection<Long> paymentIds);
}
