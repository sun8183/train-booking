package com.example.train_booking.reservation;

import com.example.train_booking.common.error.BusinessException;
import com.example.train_booking.common.error.ErrorCode;
import com.example.train_booking.reservation.domain.Reservation;
import com.example.train_booking.reservation.domain.ReservationStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("예약")
public class ReservationTest {
    private static final Duration TTL = Duration.ofMinutes(5);
    private final LocalDateTime now = LocalDateTime.of(2026, 12, 1, 10, 0);

    private Reservation heldReservation() {
        return Reservation.hold("user-1", 1L, List.of(10L, 11L), now, TTL);
    }

    private Reservation payingReservation() {
        Reservation reservation = heldReservation();
        reservation.startPayment(now);
        return reservation;
    }

    private Reservation unknownReservation() {
        Reservation reservation = payingReservation();
        reservation.markUnknown();
        return reservation;
    }

    @Nested
    @DisplayName("생성(hold)")
    class Hold {

        @Test
        @DisplayName("점유하면 HELD이다")
        void holdCreatesHeld() {
            Reservation reservation = heldReservation();

            assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.HELD);
        }

        @Test
        @DisplayName("만료 시각은 now + TTL이다")
        void setsExpiry() {
            Reservation reservation = heldReservation();

            assertThat(reservation.getExpiresAt()).isEqualTo(now.plus(TTL));
        }

        @Test
        @DisplayName("점유한 좌석 ID 목록을 가진다")
        void keepsSeatIds() {
            Reservation reservation = heldReservation();

            assertThat(reservation.getSeatIds()).containsExactly(10L, 11L);
        }

        @Test
        @DisplayName("좌석이 4개까지는 점유할 수 있다")
        void fourSeatsAllowed() {
            Reservation reservation = Reservation.hold("user-1", 1L, List.of(1L, 2L, 3L, 4L), now, TTL);

            assertThat(reservation.getSeatIds()).hasSize(4);
        }

        @Test
        @DisplayName("좌석이 5개 이상이면 점유할 수 없다")
        void moreThanFourSeatsRejected() {
            assertThatThrownBy(() -> Reservation.hold("user-1", 1L, List.of(1L, 2L, 3L, 4L, 5L), now, TTL))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SEAT_LIMIT_EXCEEDED));
        }

        @Test
        @DisplayName("좌석이 없으면 점유할 수 없다")
        void emptySeatsRejected() {
            assertThatThrownBy(() -> Reservation.hold("user-1", 1L, List.of(), now, TTL))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_SEAT_REQUEST));
        }

        @Test
        @DisplayName("같은 좌석을 중복해서 점유할 수 없다")
        void duplicateSeatsRejected() {
            assertThatThrownBy(() -> Reservation.hold("user-1", 1L, List.of(1L, 1L), now, TTL))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_SEAT_REQUEST));
        }

        @Test
        @DisplayName("전달한 좌석 목록을 바꿔도 예약의 좌석은 변하지 않는다")
        void seatIdsAreDefensivelyCopied() {
            List<Long> seatIds = new ArrayList<>(List.of(10L, 11L));
            Reservation reservation = Reservation.hold("user-1", 1L, seatIds, now, TTL);

            seatIds.add(12L);

            assertThat(reservation.getSeatIds()).containsExactly(10L, 11L);
        }
    }

    @Nested
    @DisplayName("결제 시작(startPayment)")
    class StartPayment {

        @Test
        @DisplayName("HELD이면 PAYING이 된다")
        void heldToPaying() {
            Reservation reservation = heldReservation();

            reservation.startPayment(now.plusMinutes(1));

            assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.PAYING);
        }

        @Test
        @DisplayName("TTL이 지났으면 결제를 시작할 수 없다")
        void cannotStartAfterTtl() {
            Reservation reservation = heldReservation();

            assertThatThrownBy(() -> reservation.startPayment(now.plus(TTL)))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.RESERVATION_EXPIRED));
        }

        @Test
        @DisplayName("이미 PAYING이면 결제를 다시 시작할 수 없다")
        void cannotStartPaymentTwice() {
            Reservation reservation = payingReservation();

            assertThatThrownBy(() -> reservation.startPayment(now.plusMinutes(1)))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_RESERVATION_STATUS));
        }

        @Test
        @DisplayName("EXPIRED 예약은 결제를 시작할 수 없다")
        void cannotStartPaymentWhenExpired() {
            Reservation reservation = heldReservation();
            reservation.expire(now.plus(TTL));

            assertThatThrownBy(() -> reservation.startPayment(now.plus(TTL)))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_RESERVATION_STATUS));
        }
    }

    @Nested
    @DisplayName("결제 결과(confirm / fail / markUnknown)")
    class PaymentResult {

        @Test
        @DisplayName("PAYING이면 CONFIRMED가 된다")
        void payingToConfirmed() {
            Reservation reservation = payingReservation();

            reservation.confirm();

            assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
        }

        @Test
        @DisplayName("PAYING이면 FAILED가 된다")
        void payingToFailed() {
            Reservation reservation = payingReservation();

            reservation.fail();

            assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.FAILED);
        }

        @Test
        @DisplayName("PAYING이면 UNKNOWN이 된다(결제사 응답 유실)")
        void payingToUnknown() {
            Reservation reservation = payingReservation();

            reservation.markUnknown();

            assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.UNKNOWN);
        }

        @Test
        @DisplayName("UNKNOWN이면 CONFIRMED가 될 수 있다")
        void unknownToConfirmed() {
            Reservation reservation = unknownReservation();

            reservation.confirm();

            assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CONFIRMED);
        }

        @Test
        @DisplayName("UNKNOWN이면 FAILED가 될 수 있다")
        void unknownToFailed() {
            Reservation reservation = unknownReservation();

            reservation.fail();

            assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.FAILED);
        }

        @Test
        @DisplayName("HELD에서는 결제 결과를 반영할 수 없다")
        void cannotConfirmHeld() {
            Reservation reservation = heldReservation();

            assertThatThrownBy(reservation::confirm)
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_RESERVATION_STATUS));
        }
    }

    @Nested
    @DisplayName("만료(expire)")
    class Expire {

        @Test
        @DisplayName("TTL이 지나면 HELD가 EXPIRED가 된다")
        void heldToExpired() {
            Reservation reservation = heldReservation();

            reservation.expire(now.plus(TTL));

            assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.EXPIRED);
        }

        @Test
        @DisplayName("TTL 전에는 만료시킬 수 없다")
        void cannotExpireBeforeTtl() {
            Reservation reservation = heldReservation();

            assertThatThrownBy(() -> reservation.expire(now.plusMinutes(4)))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_RESERVATION_STATUS));
        }

        @Test
        @DisplayName("PAYING 중에는 TTL이 지나도 만료되지 않는다")
        void payingNeverExpires() {
            Reservation reservation = payingReservation();

            assertThatThrownBy(() -> reservation.expire(now.plusHours(1)))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_RESERVATION_STATUS));
            assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.PAYING);
        }

        @Test
        @DisplayName("UNKNOWN 중에는 TTL이 지나도 만료되지 않는다")
        void unknownNeverExpires() {
            Reservation reservation = unknownReservation();

            assertThatThrownBy(() -> reservation.expire(now.plusHours(1)))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_RESERVATION_STATUS));
            assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.UNKNOWN);
        }
    }

    @Nested
    @DisplayName("점유 해제(cancelHold)")
    class CancelHold {

        @Test
        @DisplayName("HELD이면 CANCELED가 된다")
        void heldToCanceled() {
            Reservation reservation = heldReservation();

            reservation.cancelHold();

            assertThat(reservation.getStatus()).isEqualTo(ReservationStatus.CANCELED);
        }

        @Test
        @DisplayName("PAYING 중에는 해제할 수 없다")
        void cannotCancelPaying() {
            Reservation reservation = payingReservation();

            assertThatThrownBy(reservation::cancelHold)
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_RESERVATION_STATUS));
        }

        @Test
        @DisplayName("UNKNOWN 중에는 해제할 수 없다")
        void cannotCancelUnknown() {
            Reservation reservation = unknownReservation();

            assertThatThrownBy(reservation::cancelHold)
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_RESERVATION_STATUS));
        }
    }

    @Nested
    @DisplayName("종료 상태")
    class Terminal {

        @Test
        @DisplayName("CONFIRMED 이후에는 상태를 바꿀 수 없다")
        void confirmedIsTerminal() {
            Reservation reservation = payingReservation();
            reservation.confirm();

            assertThatThrownBy(reservation::fail)
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_RESERVATION_STATUS));
            assertThatThrownBy(reservation::cancelHold)
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_RESERVATION_STATUS));
        }
    }

}
