package com.example.train_booking.reservation.api;

import com.example.train_booking.reservation.domain.ReservationStatus;

public record PayResponse(Long reservationId, ReservationStatus status) {}
