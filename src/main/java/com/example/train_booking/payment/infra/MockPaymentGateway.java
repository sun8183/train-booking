package com.example.train_booking.payment.infra;

import com.example.train_booking.payment.domain.PaymentGateway;
import com.example.train_booking.payment.domain.PaymentResult;
import org.springframework.stereotype.Component;

@Component
public class MockPaymentGateway implements PaymentGateway {

    @Override
    public PaymentResult pay(Long reservationId) {
        return PaymentResult.SUCCESS;     // 지금은 항상 성공
    }
}
