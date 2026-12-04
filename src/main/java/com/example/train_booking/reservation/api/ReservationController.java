package com.example.train_booking.reservation.api;

import com.example.train_booking.reservation.application.ReservationService;
import com.example.train_booking.reservation.domain.ReservationStatus;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationService reservationService;

    @PostMapping("/schedules/{scheduleId}/reservations")
    @ResponseStatus(HttpStatus.CREATED)
    public HoldResponse hold(@PathVariable Long scheduleId,
                             @RequestHeader("X-User-Id") String userId,
                             @RequestBody @Valid HoldRequest request) {
        return HoldResponse.from(
                reservationService.hold(userId, scheduleId, request.seatNos(), LocalDateTime.now()));
    }

    @PostMapping("/reservations/{reservationId}/payment")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public PayResponse pay(@PathVariable Long reservationId,
                    @RequestHeader("X-User-Id") String userId) {
        ReservationStatus status = reservationService.pay(reservationId, userId, LocalDateTime.now());
        return new PayResponse(reservationId, status);
    }
}
