package com.example.train_booking.reservation;

import com.example.train_booking.TestcontainersConfiguration;
import com.example.train_booking.common.error.BusinessException;
import com.example.train_booking.common.error.ErrorCode;
import com.example.train_booking.payment.domain.PaymentGateway;
import com.example.train_booking.payment.domain.PaymentResult;
import com.example.train_booking.reservation.application.ReservationService;
import com.example.train_booking.reservation.domain.Reservation;
import com.example.train_booking.reservation.domain.ReservationStatus;
import com.example.train_booking.reservation.infra.ReservationRepository;
import com.example.train_booking.seat.domain.Seat;
import com.example.train_booking.seat.domain.SeatStatus;
import com.example.train_booking.seat.infra.SeatRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.*;

@Tag("integration")
@SpringBootTest
@TestPropertySource(properties = "spring.jpa.hibernate.ddl-auto=create")
@Import(TestcontainersConfiguration.class)
public class ReservationServiceIntegrationTest {

    private final LocalDateTime now = LocalDateTime.of(2026, 12, 1, 10, 0);

    @MockitoBean
    PaymentGateway paymentGateway;
    @Autowired
    ReservationService service;
    @Autowired
    SeatRepository seatRepository;
    @Autowired
    ReservationRepository reservationRepository;

    // 테스트 하나가 시작되기 전마다 실행
    @BeforeEach
    void cleanUp() {
        reservationRepository.deleteAll();   // 테스트가 커밋되므로 직접 비워야 함
        seatRepository.deleteAll();
    }

    @Nested
    @DisplayName("좌석 점유")
    class Hold {
        @Test
        @DisplayName("좌석을 요청하면 좌석은 HELD, 예약은 HELD로 생성된다")
        void holdCreatesHeldSeatsAndReservation() {
            // given
            seatRepository.save(Seat.create(1L, "1A"));
            seatRepository.save(Seat.create(1L, "1B"));

            // when
            Reservation reservation = service.hold("user-1", 1L, List.of("1A", "1B"), now);

            // then: DB에서 다시 읽어서 확인
            Seat s1 = seatRepository.findByScheduleIdAndSeatNo(1L, "1A").orElseThrow();
            Seat s2 = seatRepository.findByScheduleIdAndSeatNo(1L, "1B").orElseThrow();
            assertThat(s1.getStatus()).isEqualTo(SeatStatus.HELD);
            assertThat(s2.getStatus()).isEqualTo(SeatStatus.HELD);

            Reservation saved = reservationRepository.findById(reservation.getId()).orElseThrow();
            assertThat(saved.getStatus()).isEqualTo(ReservationStatus.HELD);
        }

        // 로직 결함과 롤백의 동작을 구분하지 못하는 케이스 (all-or-noting)
        @Test
        @DisplayName("하나라도 점유할 수 없으면 아무 좌석도 점유되지 않고 예약도 저장되지 않는다")
        void holdIsAllOrNothing() {
            // given
            seatRepository.save(Seat.create(1L, "1A"));                 // 점유 가능
            Seat taken = Seat.create(1L, "1B");
            taken.hold("other-user", now, Duration.ofMinutes(5));       // 이미 다른 사람이 점유
            seatRepository.save(taken);

            // when
            assertThatThrownBy(() -> service.hold("user-1", 1L, List.of("1A", "1B"), now))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SEAT_NOT_AVAILABLE));

            // then: DB에서 다시 읽어서 확인
            Seat first = seatRepository.findByScheduleIdAndSeatNo(1L, "1A").orElseThrow();
            assertThat(first.getStatus()).isEqualTo(SeatStatus.AVAILABLE);
            assertThat(reservationRepository.count()).isZero();
        }

        @Test
        @DisplayName("한 사용자가 한 운행에서 4석을 초과해 점유할 수 없다")
        void rejectsMoreThanFourSeatsPerUserAndSchedule() {
            for (String seatNo : List.of("1A", "1B", "1C", "1D", "1E")) {
                seatRepository.save(Seat.create(1L, seatNo));
            }
            service.hold("user-1", 1L, List.of("1A", "1B", "1C"), now);    // 3석 보유

            assertThatThrownBy(() -> service.hold("user-1", 1L, List.of("1D", "1E"), now))
                    .isInstanceOfSatisfying(BusinessException.class,        // 3 + 2 = 5석
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SEAT_LIMIT_EXCEEDED));

            Seat d = seatRepository.findByScheduleIdAndSeatNo(1L, "1D").orElseThrow();
            assertThat(d.getStatus()).isEqualTo(SeatStatus.AVAILABLE);
        }

        @Test
        @DisplayName("다른 운행의 예약은 4석 합계에 포함되지 않는다")
        void otherScheduleIsNotCounted() {
            for (String seatNo : List.of("1A", "1B", "1C", "1D")) {
                seatRepository.save(Seat.create(1L, seatNo));
            }
            seatRepository.save(Seat.create(2L, "1A"));
            service.hold("user-1", 1L, List.of("1A", "1B", "1C", "1D"), now);   // 운행 1에서 4석

            Reservation reservation = service.hold("user-1", 2L, List.of("1A"), now);   // 운행 2

            assertThat(reservation.getScheduleId()).isEqualTo(2L);
        }

        @Test
        @DisplayName("다른 사용자의 예약은 4석 합계에 포함되지 않는다")
        void otherUserIsNotCounted() {
            for (String seatNo : List.of("1A", "1B", "1C", "1D", "1E")) {
                seatRepository.save(Seat.create(1L, seatNo));
            }
            service.hold("user-1", 1L, List.of("1A", "1B", "1C", "1D"), now);

            Reservation reservation = service.hold("user-2", 1L, List.of("1E"), now);

            assertThat(reservation.getUserId()).isEqualTo("user-2");
        }

        @Test
        @DisplayName("같은 좌석 번호를 중복 요청하면 거부하고 좌석을 점유하지 않는다")
        void rejectsDuplicateSeatNos() {
            seatRepository.save(Seat.create(1L, "1A"));

            assertThatThrownBy(() -> service.hold("user-1", 1L, List.of("1A", "1A"), now))
                    .isInstanceOfSatisfying(BusinessException.class,        // 두 번째 hold에서 이미 HELD 상태
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SEAT_NOT_AVAILABLE));

            Seat seat = seatRepository.findByScheduleIdAndSeatNo(1L, "1A").orElseThrow();
            assertThat(seat.getStatus()).isEqualTo(SeatStatus.AVAILABLE);
        }
    }

    @Nested
    @DisplayName("결제")
    class Pay {
        private static final Duration TTL = Duration.ofMinutes(5);

        private Reservation holdTwoSeats() {
            seatRepository.save(Seat.create(1L, "1A"));
            seatRepository.save(Seat.create(1L, "1B"));
            return service.hold("user-1", 1L, List.of("1A", "1B"), now);
        }

        private Seat findSeat(String seatNo) {
            return seatRepository.findByScheduleIdAndSeatNo(1L, seatNo).orElseThrow();
        }

        private ReservationStatus statusOf(Long reservationId) {
            return reservationRepository.findById(reservationId).orElseThrow().getStatus();
        }

        @Test
        @DisplayName("결제가 성공하면 예약은 CONFIRMED, 좌석은 SOLD로 저장된다")
        void successConfirmsAndSellsSeats() {
            Reservation reservation = holdTwoSeats();
            given(paymentGateway.pay(reservation.getId())).willReturn(PaymentResult.SUCCESS);

            service.pay(reservation.getId(), "user-1", now.plusMinutes(1));

            assertThat(statusOf(reservation.getId())).isEqualTo(ReservationStatus.CONFIRMED);
            assertThat(findSeat("1A").getStatus()).isEqualTo(SeatStatus.SOLD);
            assertThat(findSeat("1B").getStatus()).isEqualTo(SeatStatus.SOLD);
        }

        @Test
        @DisplayName("결제가 실패하면 예약은 FAILED, 좌석은 AVAILABLE로 저장된다")
        void failureFailsAndReleasesSeats() {
            Reservation reservation = holdTwoSeats();
            given(paymentGateway.pay(reservation.getId())).willReturn(PaymentResult.FAILED);

            service.pay(reservation.getId(), "user-1", now.plusMinutes(1));

            assertThat(statusOf(reservation.getId())).isEqualTo(ReservationStatus.FAILED);
            assertThat(findSeat("1A").getStatus()).isEqualTo(SeatStatus.AVAILABLE);
            assertThat(findSeat("1B").getStatus()).isEqualTo(SeatStatus.AVAILABLE);
        }

        @Test
        @DisplayName("본인 예약이 아니면 거부하고 PG를 호출하지 않는다")
        void rejectsNonOwner() {
            Reservation reservation = holdTwoSeats();

            assertThatThrownBy(() -> service.pay(reservation.getId(), "user-2", now.plusMinutes(1)))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_RESERVATION_OWNER));

            verify(paymentGateway, never()).pay(any());
            assertThat(statusOf(reservation.getId())).isEqualTo(ReservationStatus.HELD);
        }

        @Test
        @DisplayName("만료된 예약은 거부하고 PG를 호출하지 않는다")
        void rejectsExpiredReservation() {
            Reservation reservation = holdTwoSeats();

            assertThatThrownBy(() -> service.pay(reservation.getId(), "user-1", now.plus(TTL)))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.RESERVATION_EXPIRED));

            verify(paymentGateway, never()).pay(any());
            assertThat(statusOf(reservation.getId())).isEqualTo(ReservationStatus.HELD);
        }

        @Test
        @DisplayName("이미 결제 성공한 예약은 다시 결제할 수 없고 PG도 다시 호출하지 않는다")
        void rejectsPayingAgainAfterSuccess() {
            Reservation r = holdTwoSeats();
            when(paymentGateway.pay(any())).thenReturn(PaymentResult.SUCCESS);
            service.pay(r.getId(), "user-1", now);

            assertThatThrownBy(() -> service.pay(r.getId(), "user-1", now))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_RESERVATION_STATUS));

            verify(paymentGateway, times(1)).pay(any());          // PG는 한 번만
            assertThat(statusOf(r.getId())).isEqualTo(ReservationStatus.CONFIRMED);
        }

        @Test
        @DisplayName("결제 실패로 풀린 좌석은 다른 사용자가 다시 점유할 수 있다")
        void failedPaymentFreesSeatsForOtherUsers() {
            Reservation r = holdTwoSeats();                        // user-1이 1A, 1B 점유
            when(paymentGateway.pay(any())).thenReturn(PaymentResult.FAILED);
            service.pay(r.getId(), "user-1", now);

            // 다른 사용자가 같은 좌석을 다시 잡을 수 있어야 함
            Reservation other = service.hold("user-2", 1L, List.of("1A", "1B"), now);

            assertThat(other.getStatus()).isEqualTo(ReservationStatus.HELD);
        }
    }
}
