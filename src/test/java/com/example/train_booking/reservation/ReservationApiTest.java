package com.example.train_booking.reservation;

import com.example.train_booking.TestcontainersConfiguration;
import com.example.train_booking.payment.domain.PaymentGateway;
import com.example.train_booking.payment.domain.PaymentResult;
import com.example.train_booking.reservation.domain.ReservationStatus;
import com.example.train_booking.reservation.infra.ReservationRepository;
import com.example.train_booking.seat.domain.Seat;
import com.example.train_booking.seat.domain.SeatStatus;
import com.example.train_booking.seat.infra.SeatRepository;

// JUnit / 테스트
import org.junit.jupiter.api.*;

// Spring
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

// static
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@Tag("integration")
@SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=create")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@DisplayName("예약 API (E2E)")
class ReservationApiTest {

    @Autowired MockMvc mockMvc;
    @Autowired SeatRepository seatRepository;
    @Autowired ReservationRepository reservationRepository;
    @MockitoBean PaymentGateway paymentGateway;

    @BeforeEach
    void cleanUp() {
        reservationRepository.deleteAll();
        seatRepository.deleteAll();
    }

    @Nested
    @DisplayName("[POST] /api/schedules/{scheduleId}/reservations - 좌석 점유")
    class Hold {

        @Test
        @DisplayName("한 운행에 5석을 요청하면 409 Conflict")
        void overLimitReturnsConflict() throws Exception {
            mockMvc.perform(post("/api/schedules/1/reservations")
                            .header("X-User-Id", "user-1")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"seatNos":["1A","1B","1C","1D","1E"]}
                                    """))
                    .andExpect(status().isConflict());
        }

        @Test
        @DisplayName("X-User-Id 헤더가 없으면 400 Bad Request")
        void missingUserHeaderReturnsBadRequest() throws Exception {
            mockMvc.perform(post("/api/schedules/1/reservations")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"seatNos":["1A"]}
                                    """))
                    .andExpect(status().isBadRequest());
        }

        @Test
        @DisplayName("좌석 목록이 null 이면 400 Bad Request (REQUEST 검증)")
        void emptySeatNosReturnsBadRequest() throws Exception {
            mockMvc.perform(post("/api/schedules/1/reservations")
                            .header("X-User-Id", "user-1")
                            .contentType(MediaType.APPLICATION_JSON)
                            )
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("[POST] /api/reservations/{id}/payment - 결제")
    class Payment {

        @Test
        @DisplayName("점유 후 결제에 성공하면 204, 예약은 확정되고 좌석은 판매된다")
        void successConfirmsReservationAndSellsSeats() throws Exception {
            seatRepository.save(Seat.create(1L, "1A"));
            seatRepository.save(Seat.create(1L, "1B"));
            when(paymentGateway.pay(any())).thenReturn(PaymentResult.SUCCESS);

            mockMvc.perform(post("/api/schedules/1/reservations")
                            .header("X-User-Id", "user-1")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"seatNos":["1A","1B"]}
                                    """))
                    .andExpect(status().isCreated());

            Long reservationId = reservationRepository.findAll().get(0).getId();

            mockMvc.perform(post("/api/reservations/{id}/payment", reservationId)
                            .header("X-User-Id", "user-1"))
                    .andExpect(status().isNoContent());

            assertThat(reservationRepository.findById(reservationId).get().getStatus())
                    .isEqualTo(ReservationStatus.CONFIRMED);
            assertThat(seatRepository.findAll())
                    .extracting(Seat::getStatus)
                    .containsOnly(SeatStatus.SOLD);
        }

        @Test
        @DisplayName("점유 후 결제에 실패하면 204, 예약은 실패 처리되고 좌석은 다시 판매 가능해진다")
        void failureFailsReservationAndReleasesSeats() throws Exception {
            seatRepository.save(Seat.create(1L, "1A"));
            when(paymentGateway.pay(any())).thenReturn(PaymentResult.FAILED);

            mockMvc.perform(post("/api/schedules/1/reservations")
                            .header("X-User-Id", "user-1")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {"seatNos":["1A"]}
                                    """))
                    .andExpect(status().isCreated());

            Long reservationId = reservationRepository.findAll().get(0).getId();

            mockMvc.perform(post("/api/reservations/{id}/payment", reservationId)
                            .header("X-User-Id", "user-1"))
                    .andExpect(status().isNoContent());

            assertThat(reservationRepository.findById(reservationId).get().getStatus())
                    .isEqualTo(ReservationStatus.FAILED);
            assertThat(seatRepository.findAll())
                    .extracting(Seat::getStatus)
                    .containsOnly(SeatStatus.AVAILABLE);
        }
    }
}