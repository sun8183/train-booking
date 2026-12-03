package com.example.train_booking.payment.domain;

public interface PaymentGateway {
    PaymentResult pay(Long reservationId);
}
