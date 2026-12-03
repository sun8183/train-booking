package com.example.train_booking.reservation;

import com.example.train_booking.TestcontainersConfiguration;
import com.example.train_booking.reservation.domain.Reservation;
import com.example.train_booking.reservation.domain.ReservationStatus;
import com.example.train_booking.reservation.infra.ReservationRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("integration")
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create")
// 현재 버전에서 없어도 되는 어노테이션이나 유지 (h2 디비를 사용하지 않게 하는 옵션)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
public class ReservationRepositoryTest {

    private static final Duration TTL = Duration.ofMinutes(5);
    private final LocalDateTime now = LocalDateTime.of(2026, 12, 1, 10, 0);

    @Autowired
    ReservationRepository reservationRepository;

    @Autowired
    TestEntityManager entityManager;

    private Reservation saveReservation(String userId, Long scheduleId, List<Long> seatIds) {
        return reservationRepository.saveAndFlush(
                Reservation.hold(userId, scheduleId, seatIds, now, TTL));
    }

    @Test
    @DisplayName("예약과 좌석 ID 목록이 DB에 저장되고 복원된다")
    void saveAndRestore() {
        // given
        Reservation saved = saveReservation("user-1", 1L, List.of(10L, 11L));
        entityManager.clear();

        // when
        Reservation found = reservationRepository.findById(saved.getId()).orElseThrow();

        // then
        assertThat(found.getUserId()).isEqualTo("user-1");
        assertThat(found.getScheduleId()).isEqualTo(1L);
        assertThat(found.getStatus()).isEqualTo(ReservationStatus.HELD);
        assertThat(found.getExpiresAt()).isEqualTo(now.plus(TTL));
        assertThat(found.getSeatIds()).containsExactlyInAnyOrder(10L, 11L);
    }

    @Test
    @DisplayName("변경된 상태가 DB에 반영된다")
    void statusChangeIsPersisted() {
        // given
        Reservation saved = saveReservation("user-1", 1L, List.of(10L));
        saved.startPayment(now.plusMinutes(1));
        reservationRepository.saveAndFlush(saved);
        entityManager.clear();

        // when
        Reservation found = reservationRepository.findById(saved.getId()).orElseThrow();

        // then
        assertThat(found.getStatus()).isEqualTo(ReservationStatus.PAYING);
    }

    @Test
    @DisplayName("사용자와 운행으로 예약 목록을 조회한다")
    void findByUserAndSchedule() {
        // given
        saveReservation("user-1", 1L, List.of(10L));
        saveReservation("user-1", 1L, List.of(11L));
        saveReservation("user-1", 2L, List.of(12L));   // 다른 운행
        saveReservation("user-2", 1L, List.of(13L));   // 다른 사용자

        // when
        List<Reservation> found =
                reservationRepository.findByUserIdAndScheduleId("user-1", 1L);

        // then
        assertThat(found).hasSize(2);
        assertThat(found).extracting(Reservation::getUserId).containsOnly("user-1");
        assertThat(found).extracting(Reservation::getScheduleId).containsOnly(1L);
    }
}
