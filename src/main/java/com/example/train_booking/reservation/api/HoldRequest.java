package com.example.train_booking.reservation.api;

import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record HoldRequest(@NotEmpty List<String> seatNos) {}
