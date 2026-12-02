package com.example.train_booking.seat;

import com.example.train_booking.seat.domain.Seat;
import com.example.train_booking.seat.domain.SeatStatus;
import com.example.train_booking.seat.infra.SeatRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import com.example.train_booking.TestcontainersConfiguration;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Tag("integration")
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(TestcontainersConfiguration.class)
public class SeatRepositoryTest {

    private static final Duration TTL = Duration.ofMinutes(5);
    private final LocalDateTime now = LocalDateTime.of(2026, 12, 1, 10, 0);

    @Autowired
    SeatRepository seatRepository;

    @Autowired
    TestEntityManager entityManager;

    private Seat saveSeat(Long scheduleId, String seatNo) {
        return seatRepository.saveAndFlush(Seat.create(scheduleId, seatNo));
    }

    @Test
    @DisplayName("같은 운행의 같은 좌석 번호는 중복 저장할 수 없다")
    void duplicateSeatIsRejected() {
        // given
        saveSeat(1L, "1A");

        // when & then
        assertThatThrownBy(() -> saveSeat(1L, "1A"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("좌석을 저장하고 운행 ID와 좌석 번호로 조회할 수 있다")
    void saveAndFind() {
        // given
        saveSeat(1L, "1A");

        // when
        Optional<Seat> found = seatRepository.findByScheduleIdAndSeatNo(1L, "1A");

        // then
        assertThat(found).isPresent();
        assertThat(found.get().getStatus()).isEqualTo(SeatStatus.AVAILABLE);
    }

    @Test
    @DisplayName("점유 상태(상태, 점유자, 만료 시각)가 DB에 저장되고 복원된다")
    void holdIsPersisted() {
        // given
        Seat seat = saveSeat(1L, "1A");
        seat.hold("user-1", now, TTL);
        seatRepository.saveAndFlush(seat);
        entityManager.clear();   // 1차 캐시를 비워서 실제 DB에서 다시 읽게 함

        // when
        Seat found = seatRepository.findById(seat.getId()).orElseThrow();

        // then
        assertThat(found.getStatus()).isEqualTo(SeatStatus.HELD);
        assertThat(found.getHeldBy()).isEqualTo("user-1");
        assertThat(found.getHoldExpiresAt()).isEqualTo(now.plus(TTL));
    }

    @Test
    @DisplayName("운행별로 AVAILABLE 좌석 수를 센다")
    void countAvailableByschedule() {
        // given
        saveSeat(1L, "1A");                       // 다른 운행
        saveSeat(2L, "1A");
        saveSeat(2L, "1B");
        Seat held = saveSeat(2L, "1C");           // HELD는 세지 않아야 함
        held.hold("user-1", now, TTL);
        seatRepository.saveAndFlush(held);

        // when
        long count = seatRepository.countByScheduleIdAndStatus(2L, SeatStatus.AVAILABLE);

        // then
        assertThat(count).isEqualTo(2);
    }

    @Test
    @DisplayName("운행별로 좌석 목록을 조회한다")
    void findSeatsBySchedule() {
        // given
        saveSeat(1L, "1A");                       // 다른 운행
        saveSeat(2L, "1A");
        saveSeat(2L, "1B");

        // when
        List<Seat> seats = seatRepository.findByScheduleId(2L);

        // then
        assertThat(seats).hasSize(2);
        assertThat(seats).extracting(Seat::getSeatNo)
                .containsExactlyInAnyOrder("1A", "1B");
    }
}
