package com.example.train_booking.seat.infra;

import com.example.train_booking.seat.domain.Seat;
import com.example.train_booking.seat.domain.SeatStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SeatRepository extends JpaRepository<Seat, Long> {

    Optional<Seat> findByScheduleIdAndSeatNo(Long scheduleId, String seatNo);

    long countByScheduleIdAndStatus(Long scheduleId, SeatStatus status);

    List<Seat> findByScheduleId(Long scheduleId);
}
