package com.example.train_booking.reservation.infra;

import com.example.train_booking.reservation.domain.Reservation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {

    List<Reservation> findByUserIdAndScheduleId(String userId, Long scheduleId);
}