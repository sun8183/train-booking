package com.example.train_booking.reservation.api;

import com.example.train_booking.reservation.domain.Reservation;
import com.example.train_booking.reservation.domain.ReservationStatus;

import java.time.LocalDateTime;

public record HoldResponse(Long reservationId, ReservationStatus status, LocalDateTime expiresAt) {
    static HoldResponse from(Reservation r) {
        return new HoldResponse(r.getId(), r.getStatus(), r.getExpiresAt());
    }
}
