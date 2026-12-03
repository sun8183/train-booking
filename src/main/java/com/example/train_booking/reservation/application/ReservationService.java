package com.example.train_booking.reservation.application;

import com.example.train_booking.common.error.BusinessException;
import com.example.train_booking.payment.domain.PaymentGateway;
import com.example.train_booking.payment.domain.PaymentResult;
import com.example.train_booking.reservation.domain.Reservation;
import com.example.train_booking.reservation.domain.ReservationStatus;
import com.example.train_booking.reservation.infra.ReservationRepository;
import com.example.train_booking.seat.domain.Seat;
import com.example.train_booking.seat.infra.SeatRepository;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static com.example.train_booking.common.error.ErrorCode.*;

@Service
@RequiredArgsConstructor
public class ReservationService {
    private static final Duration HOLD_TTL = Duration.ofMinutes(5);
    private static final int MAX_SEATS_PER_USER = 4;

    private final SeatRepository seatRepository;
    private final ReservationRepository reservationRepository;
    private final PaymentGateway paymentGateway;

    private final TransactionTemplate tx;

    @Transactional
    public Reservation hold(String userId, Long scheduleId,
                            List<String> seatNos, LocalDateTime now) {
        // 1. 사용자 보유 좌석 합계 검사 (좌석을 건드리기 전에)
        int alreadyHeld = reservationRepository.findByUserIdAndScheduleId(userId, scheduleId)
                .stream()
                .filter(reservation -> reservation.isHoldingSeats(now))
                .mapToInt(reservation -> reservation.getSeatIds().size())
                .sum();

        if (alreadyHeld + seatNos.size() > MAX_SEATS_PER_USER) {
            throw new BusinessException(SEAT_LIMIT_EXCEEDED, "같은 열차에서는 최대 " + MAX_SEATS_PER_USER + "석까지 예약할 수 있습니다");
        }

        // 2. 좌석 조회 (없으면 거부)
        List<Seat> seats = seatNos.stream()
                .map(seatNo -> seatRepository.findByScheduleIdAndSeatNo(scheduleId, seatNo)
                        .orElseThrow(() ->
                                new BusinessException(SEAT_NOT_FOUND)))
                .toList();

        // 3. 좌석 점유
        seats.forEach(seat -> seat.hold(userId, now, HOLD_TTL));

        // 4. 예약 생성 및 저장
        List<Long> seatIds = seats.stream().map(Seat::getId).toList();
        Reservation reservation = Reservation.hold(userId, scheduleId, seatIds, now, HOLD_TTL);
        return reservationRepository.save(reservation);
    }

    public ReservationStatus pay(Long reservationId, String userId, LocalDateTime now){
        tx.executeWithoutResult(s -> startPayment(reservationId, userId, now));   // TX1: PAYING 커밋
        PaymentResult result = paymentGateway.pay(reservationId);                 // DB 밖
        tx.executeWithoutResult(s -> applyResult(reservationId, userId, result)); // TX2

        return result == PaymentResult.SUCCESS ? ReservationStatus.CONFIRMED : ReservationStatus.FAILED;
    }

    private void startPayment(Long reservationId, String userId, LocalDateTime now) {
        Reservation reservation = find(reservationId);
        if (!reservation.getUserId().equals(userId)) {
            throw new BusinessException(NOT_RESERVATION_OWNER);
        }
        reservation.startPayment(now);
    }

    private void applyResult(Long reservationId, String userId, PaymentResult result) {
        Reservation reservation = find(reservationId);
        List<Seat> seats = seatRepository.findAllById(reservation.getSeatIds());
        if (result == PaymentResult.SUCCESS) {
            reservation.confirm();
            seats.forEach(seat -> seat.sell(userId));
        } else {
            reservation.fail();
            seats.forEach(seat -> seat.release(userId));
        }
    }

    private Reservation find(Long id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new BusinessException(RESERVATION_NOT_FOUND));
    }
}
