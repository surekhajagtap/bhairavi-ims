package in.bhairavi.app.settings.infra;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import in.bhairavi.app.settings.domain.Holiday;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface HolidayRepository extends JpaRepository<Holiday, UUID> {

    @Query("""
            select h from Holiday h where h.deletedAt is null and h.date between :from and :to order by h.date
            """)
    List<Holiday> findActiveBetween(LocalDate from, LocalDate to);

    @Query("select h from Holiday h where h.deletedAt is null and h.date = :date")
    Optional<Holiday> findActiveOn(LocalDate date);

    @Query("select h from Holiday h where h.deletedAt is null and h.id = :id")
    Optional<Holiday> findActive(UUID id);
}
