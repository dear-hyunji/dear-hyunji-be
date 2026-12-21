package com.dearhyunji.guest.payment.service;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.dearhyunji.guest.payment.repository.PaymentRepository;
import com.dearhyunji.guest.wallet.service.port.PaymentAmountReader;

@Service
public class PaymentAmountQueryService implements PaymentAmountReader {

    private final PaymentRepository paymentRepository;

    public PaymentAmountQueryService(PaymentRepository paymentRepository) {
        this.paymentRepository = paymentRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Long> getAmountsWon(Collection<Long> paymentIds) {
        if (paymentIds.isEmpty()) {
            return Map.of();
        }
        return paymentRepository.findAmountsWon(paymentIds).stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));
    }
}
