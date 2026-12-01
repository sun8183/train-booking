package com.example.train_booking.reservation;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

public class Reservation {

    private static final int MAX_SEATS = 4;

    private String userId;
    private Long scheduleId;
    private List<Long> seatIds;
    private ReservationStatus status;
    private LocalDateTime expiresAt;

    private Reservation() {
    }

    public static Reservation hold(String userId, Long scheduleId, List<Long> seatIds,
                                   LocalDateTime now, Duration ttl) {
        validateSeatIds(seatIds);

        Reservation reservation = new Reservation();
        reservation.userId = userId;
        reservation.scheduleId = scheduleId;
        reservation.seatIds = List.copyOf(seatIds);
        reservation.status = ReservationStatus.HELD;
        reservation.expiresAt = now.plus(ttl);
        return reservation;
    }

    public void startPayment(LocalDateTime now) {
        requireStatus(ReservationStatus.HELD);
        if (!now.isBefore(expiresAt)) {
            throw new IllegalStateException("점유 시간이 지나 결제를 시작할 수 없습니다");
        }
        this.status = ReservationStatus.PAYING;
    }

    public void confirm() {
        requireStatus(ReservationStatus.PAYING, ReservationStatus.UNKNOWN);
        this.status = ReservationStatus.CONFIRMED;
    }

    public void fail() {
        requireStatus(ReservationStatus.PAYING, ReservationStatus.UNKNOWN);
        this.status = ReservationStatus.FAILED;
    }

    public void markUnknown() {
        requireStatus(ReservationStatus.PAYING);
        this.status = ReservationStatus.UNKNOWN;
    }

    public void expire(LocalDateTime now) {
        requireStatus(ReservationStatus.HELD);
        if (now.isBefore(expiresAt)) {
            throw new IllegalStateException("아직 만료 시각 전입니다");
        }
        this.status = ReservationStatus.EXPIRED;
    }

    public void cancelHold() {
        requireStatus(ReservationStatus.HELD);
        this.status = ReservationStatus.CANCELED;
    }

    private static void validateSeatIds(List<Long> seatIds) {
        if (seatIds == null || seatIds.isEmpty()) {
            throw new IllegalArgumentException("좌석은 1개 이상이어야 합니다");
        }
        if (seatIds.size() > MAX_SEATS) {
            throw new IllegalArgumentException("한 번에 최대 " + MAX_SEATS + "석까지 점유할 수 있습니다");
        }
        if (seatIds.stream().distinct().count() != seatIds.size()) {
            throw new IllegalArgumentException("같은 좌석을 중복해서 점유할 수 없습니다");
        }
    }

    // 현재 상태를 처리할 수 있는 상태인지 확인하는 함수
    private void requireStatus(ReservationStatus... allowed) {
        for (ReservationStatus s : allowed) {
            if (status == s) {
                return;
            }
        }
        throw new IllegalStateException("현재 상태(" + status + ")에서는 처리할 수 없습니다");
    }

    public String getUserId() {
        return userId;
    }

    public Long getScheduleId() {
        return scheduleId;
    }

    public List<Long> getSeatIds() {
        return seatIds;
    }

    public ReservationStatus getStatus() {
        return status;
    }

    public LocalDateTime getExpiresAt() {
        return expiresAt;
    }
}