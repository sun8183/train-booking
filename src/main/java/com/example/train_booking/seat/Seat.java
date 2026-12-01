package com.example.train_booking.seat;

import java.time.Duration;
import java.time.LocalDateTime;

public class Seat {

    private SeatStatus status;
    private String heldBy;
    private LocalDateTime holdExpiresAt;

    private Seat() {
    }

    public static Seat create(Long scheduleId, String seatNo) {
        Seat seat = new Seat();
        seat.status = SeatStatus.AVAILABLE;
        return seat;
    }

    public void hold(String userId, LocalDateTime now, Duration ttl) {
        if (!isHoldable(now)) {
            throw new SeatNotAvailableException("점유할 수 없는 좌석입니다: " + status);
        }
        this.status = SeatStatus.HELD;
        this.heldBy = userId;
        this.holdExpiresAt = now.plus(ttl);
    }

    public void sell(String userId) {
        requireHeldBy(userId);
        this.status = SeatStatus.SOLD;
    }

    public void release(String userId) {
        requireHeldBy(userId);
        this.status = SeatStatus.AVAILABLE;
        this.heldBy = null;
        this.holdExpiresAt = null;
    }

    private boolean isHoldable(LocalDateTime now) {
        if (status == SeatStatus.AVAILABLE) {
            return true;
        }
        return status == SeatStatus.HELD && !now.isBefore(holdExpiresAt);
    }

    private void requireHeldBy(String userId) {
        if (status != SeatStatus.HELD || !userId.equals(heldBy)) {
            throw new SeatNotAvailableException("점유자만 처리할 수 있습니다");
        }
    }


    public SeatStatus getStatus() {
        return status;
    }

    public String getHeldBy() {
        return heldBy;
    }

    public LocalDateTime getHoldExpiresAt() {
        return holdExpiresAt;
    }
}
