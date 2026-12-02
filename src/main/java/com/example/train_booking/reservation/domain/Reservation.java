package com.example.train_booking.reservation.domain;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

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
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(scheduleId, "scheduleId");
        Objects.requireNonNull(now, "now");
        Objects.requireNonNull(ttl, "ttl");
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
        requireCanMoveTo(ReservationStatus.PAYING);
        if (!now.isBefore(expiresAt)) {
            throw new IllegalStateException("점유 시간이 지나 결제를 시작할 수 없습니다");
        }
        this.status = ReservationStatus.PAYING;
    }

    public void confirm() {
        transitionTo(ReservationStatus.CONFIRMED);
    }

    public void fail() {
        transitionTo(ReservationStatus.FAILED);
    }

    public void markUnknown() {
        transitionTo(ReservationStatus.UNKNOWN);
    }

    public void expire(LocalDateTime now) {
        requireCanMoveTo(ReservationStatus.EXPIRED);
        if (now.isBefore(expiresAt)) {
            throw new IllegalStateException("아직 만료 시각 전입니다");
        }
        this.status = ReservationStatus.EXPIRED;
    }

    public void cancelHold() {
        transitionTo(ReservationStatus.CANCELED);
    }

    private static void validateSeatIds(List<Long> seatIds) {
        if (seatIds == null || seatIds.isEmpty()) {
            throw new IllegalArgumentException("좌석은 1개 이상이어야 합니다");
        }
        if (seatIds.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("좌석 ID는 비어 있을 수 없습니다");
        }
        if (seatIds.size() > MAX_SEATS) {
            throw new IllegalArgumentException("한 번에 최대 " + MAX_SEATS + "석까지 점유할 수 있습니다");
        }
        if (seatIds.stream().distinct().count() != seatIds.size()) {
            throw new IllegalArgumentException("같은 좌석을 중복해서 점유할 수 없습니다");
        }
    }

    private void requireCanMoveTo(ReservationStatus next) {
        if (!status.canMoveTo(next)) {
            throw new IllegalStateException(status + " → " + next + " 전이는 허용되지 않습니다");
        }
    }

    private void transitionTo(ReservationStatus next) {
        requireCanMoveTo(next);
        this.status = next;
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