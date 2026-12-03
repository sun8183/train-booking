package com.example.train_booking.seat.domain;

import com.example.train_booking.common.error.BusinessException;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Duration;
import java.time.LocalDateTime;

import static com.example.train_booking.common.error.ErrorCode.SEAT_NOT_AVAILABLE;
import static com.example.train_booking.common.error.ErrorCode.SEAT_NOT_HELD_BY_USER;

@Entity
@Table(
        name = "seat",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_seat_schedule_seat_no",
                columnNames = {"schedule_id", "seat_no"}
        )
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Seat {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "schedule_id", nullable = false)
    private Long scheduleId;

    @Column(name = "seat_no", nullable = false)
    private String seatNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SeatStatus status;

    @Column(name = "held_by")
    private String heldBy;

    @Column(name = "hold_expires_at")
    private LocalDateTime holdExpiresAt;

    public static Seat create(Long scheduleId, String seatNo) {
        Seat seat = new Seat();
        seat.scheduleId = scheduleId;
        seat.seatNo = seatNo;
        seat.status = SeatStatus.AVAILABLE;
        return seat;
    }

    public void hold(String userId, LocalDateTime now, Duration ttl) {
        if (!isHoldable(now)) {
            throw new BusinessException(SEAT_NOT_AVAILABLE);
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
            throw new BusinessException(SEAT_NOT_HELD_BY_USER);
        }
    }
}
