package com.example.train_booking.seat;

import com.example.train_booking.common.error.BusinessException;
import com.example.train_booking.common.error.ErrorCode;
import com.example.train_booking.seat.domain.Seat;
import com.example.train_booking.seat.domain.SeatStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("좌석")
class SeatTest {

    private static final Duration TTL = Duration.ofMinutes(5);
    private final LocalDateTime now = LocalDateTime.of(2026, 12, 1, 10, 0);

    @DisplayName("생성")
    @Nested
    class Create {

        @Test
        @DisplayName("생성된 좌석은 AVAILABLE이다")
        void newSeatIsAvailable() {
            // given & when
            Seat seat = Seat.create(1L, "1A");

            // then
            assertThat(seat.getStatus()).isEqualTo(SeatStatus.AVAILABLE);
        }
    }

    @DisplayName("점유(hold)")
    @Nested
    class Hold {

        @Test
        @DisplayName("AVAILABLE 좌석을 점유하면 HELD가 된다")
        void holdAvailableSeat() {
            // given
            Seat seat = Seat.create(1L, "1A");

            // when
            seat.hold("user-1", now, TTL);

            // then
            assertThat(seat.getStatus()).isEqualTo(SeatStatus.HELD);
        }

        @Test
        @DisplayName("점유하면 만료 시각은 now + TTL이다")
        void holdSetsExpiry() {
            // given
            Seat seat = Seat.create(1L, "1A");

            // when
            seat.hold("user-1", now, TTL);

            // then
            assertThat(seat.getHoldExpiresAt()).isEqualTo(now.plus(TTL));
        }

        @Test
        @DisplayName("점유하면 점유자가 기록된다")
        void holdRecordsHolder() {
            // given
            Seat seat = Seat.create(1L, "1A");

            // when
            seat.hold("user-1", now, TTL);

            // then
            assertThat(seat.getHeldBy()).isEqualTo("user-1");
        }

        @Test
        @DisplayName("HELD 좌석은 다른 사용자가 점유할 수 없다")
        void cannotHoldHeldSeat() {
            // given
            Seat seat = Seat.create(1L, "1A");
            seat.hold("user-1", now, TTL);

            // when & then
            assertThatThrownBy(() -> seat.hold("user-2", now.plusMinutes(1), TTL))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SEAT_NOT_AVAILABLE));
        }

        @Test
        @DisplayName("TTL이 지나면 다른 사용자가 재점유할 수 있다")
        void canHoldAfterExpiry() {
            // given
            Seat seat = Seat.create(1L, "1A");
            seat.hold("user-1", now, TTL);

            // when
            seat.hold("user-2", now.plus(TTL), TTL);

            // then
            assertThat(seat.getHeldBy()).isEqualTo("user-2");
            assertThat(seat.getHoldExpiresAt()).isEqualTo(now.plus(TTL).plus(TTL));
        }

        @Test
        @DisplayName("SOLD 좌석은 점유할 수 없다")
        void cannotHoldSoldSeat() {
            // given
            Seat seat = Seat.create(1L, "1A");
            seat.hold("user-1", now, TTL);
            seat.sell("user-1");

            // when & then
            assertThatThrownBy(() -> seat.hold("user-2", now.plusHours(1), TTL))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SEAT_NOT_AVAILABLE));
        }

        @Test
        @DisplayName("만료 직전(4분 59초)에는 다른 사용자가 점유할 수 없다")
        void cannotHoldJustBeforeExpiry() {
            // given
            Seat seat = Seat.create(1L, "1A");
            seat.hold("user-1", now, TTL);

            // when & then
            assertThatThrownBy(() -> seat.hold("user-2", now.plusMinutes(4).plusSeconds(59), TTL))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SEAT_NOT_AVAILABLE));
        }

        @Test
        @DisplayName("만료 시각 정각(5분)에는 다른 사용자가 점유할 수 있다")
        void canHoldAtExactExpiry() {
            // given
            Seat seat = Seat.create(1L, "1A");
            seat.hold("user-1", now, TTL);

            // when
            seat.hold("user-2", now.plus(TTL), TTL);

            // then
            assertThat(seat.getHeldBy()).isEqualTo("user-2");
        }
    }

    @DisplayName("판매 확정(sell)")
    @Nested
    class Sell {

        @Test
        @DisplayName("점유자는 HELD 좌석을 SOLD로 확정할 수 있다")
        void holderCanSell() {
            // given
            Seat seat = Seat.create(1L, "1A");
            seat.hold("user-1", now, TTL);

            // when
            seat.sell("user-1");

            // then
            assertThat(seat.getStatus()).isEqualTo(SeatStatus.SOLD);
        }

        @Test
        @DisplayName("점유자가 아니면 SOLD로 확정할 수 없다")
        void nonHolderCannotSell() {
            // given
            Seat seat = Seat.create(1L, "1A");
            seat.hold("user-1", now, TTL);

            // when & then
            assertThatThrownBy(() -> seat.sell("user-2"))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SEAT_NOT_HELD_BY_USER));
            assertThat(seat.getStatus()).isEqualTo(SeatStatus.HELD);
        }
    }

    @DisplayName("점유 해제(release)")
    @Nested
    class Release {

        @Test
        @DisplayName("점유자가 해제하면 AVAILABLE로 돌아가고 점유 정보가 지워진다")
        void holderCanRelease() {
            // given
            Seat seat = Seat.create(1L, "1A");
            seat.hold("user-1", now, TTL);

            // when
            seat.release("user-1");

            // then
            assertThat(seat.getStatus()).isEqualTo(SeatStatus.AVAILABLE);
            assertThat(seat.getHeldBy()).isNull();
            assertThat(seat.getHoldExpiresAt()).isNull();
        }

        @Test
        @DisplayName("점유자가 아니면 해제할 수 없다")
        void nonHolderCannotRelease() {
            // given
            Seat seat = Seat.create(1L, "1A");
            seat.hold("user-1", now, TTL);

            // when & then
            assertThatThrownBy(() -> seat.release("user-2"))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SEAT_NOT_HELD_BY_USER));
            assertThat(seat.getStatus()).isEqualTo(SeatStatus.HELD);
        }

        @Test
        @DisplayName("SOLD 좌석은 해제할 수 없다")
        void cannotReleaseSoldSeat() {
            // given
            Seat seat = Seat.create(1L, "1A");
            seat.hold("user-1", now, TTL);
            seat.sell("user-1");

            // when & then
            assertThatThrownBy(() -> seat.release("user-1"))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SEAT_NOT_HELD_BY_USER));
            assertThat(seat.getStatus()).isEqualTo(SeatStatus.SOLD);
        }
    }
}