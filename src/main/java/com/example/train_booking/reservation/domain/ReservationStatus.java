package com.example.train_booking.reservation.domain;

public enum ReservationStatus {
    HELD, PAYING, CONFIRMED, FAILED, UNKNOWN, EXPIRED, CANCELED;

    public boolean canMoveTo(ReservationStatus next) {
        return switch (this) {
            case HELD -> next == PAYING || next == EXPIRED || next == CANCELED;
            case PAYING -> next == CONFIRMED || next == FAILED || next == UNKNOWN;
            case UNKNOWN -> next == CONFIRMED || next == FAILED;
            case CONFIRMED, FAILED, EXPIRED, CANCELED -> false;
        };
    }
}
