package in.bhairavi.app.attendance.infra;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import in.bhairavi.app.attendance.domain.Attendance;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttendanceRepository extends JpaRepository<Attendance, UUID> {

    Optional<Attendance> findByUserIdAndWorkDate(UUID userId, LocalDate workDate);

    List<Attendance> findByUserIdAndWorkDateBetweenOrderByWorkDate(UUID userId, LocalDate from, LocalDate to);

    List<Attendance> findByWorkDateAndUserIdInOrderByInAt(LocalDate workDate, Collection<UUID> userIds);

    List<Attendance> findByWorkDateOrderByInAt(LocalDate workDate);

    List<Attendance> findByWorkDateBetween(LocalDate from, LocalDate to);
}
