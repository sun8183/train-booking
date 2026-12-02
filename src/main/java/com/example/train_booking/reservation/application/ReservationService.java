package com.example.train_booking.reservation.application;

import com.example.train_booking.reservation.domain.Reservation;
import com.example.train_booking.reservation.infra.ReservationRepository;
import com.example.train_booking.seat.domain.Seat;
import com.example.train_booking.seat.infra.SeatRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
@RequiredArgsConstructor
public class ReservationService {
    private static final Duration HOLD_TTL = Duration.ofMinutes(5);
    private static final int MAX_SEATS_PER_USER = 4;

    private final SeatRepository seatRepository;
    private final ReservationRepository reservationRepository;

    public Reservation hold(String userId, Long scheduleId,
                            List<String> seatNos, LocalDateTime now) {
        // 1. 사용자 보유 좌석 합계 검사 (좌석을 건드리기 전에)
        int alreadyHeld = reservationRepository.findByUserIdAndScheduleId(userId, scheduleId)
                .stream()
                .filter(reservation -> reservation.isHoldingSeats(now))
                .mapToInt(reservation -> reservation.getSeatIds().size())
                .sum();

        if (alreadyHeld + seatNos.size() > MAX_SEATS_PER_USER) {
            throw new IllegalStateException(
                    "한 운행에서 최대 " + MAX_SEATS_PER_USER + "석까지만 점유할 수 있습니다");
        }

        // 2. 좌석 조회 (없으면 거부)
        List<Seat> seats = seatNos.stream()
                .map(seatNo -> seatRepository.findByScheduleIdAndSeatNo(scheduleId, seatNo)
                        .orElseThrow(() ->
                                new IllegalArgumentException("존재하지 않는 좌석입니다: " + seatNo)))
                .toList();

        // 3. 좌석 점유
        seats.forEach(seat -> seat.hold(userId, now, HOLD_TTL));

        // 4. 예약 생성 및 저장
        List<Long> seatIds = seats.stream().map(Seat::getId).toList();
        Reservation reservation = Reservation.hold(userId, scheduleId, seatIds, now, HOLD_TTL);
        return reservationRepository.save(reservation);
    }
}
