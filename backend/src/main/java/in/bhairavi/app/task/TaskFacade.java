package in.bhairavi.app.task;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

/** Public API of the to-do module. */
public interface TaskFacade {

    /** An outside-office to-do (ATT-04) the person is doing on this IST date (open, already given), if any. */
    Optional<OutsideTask> outsideOfficeTask(UUID userId, LocalDate day);

    record OutsideTask(UUID id, String title) {
    }

    /** Where an outside-office to-do is: the place as typed, and its map position if given. */
    record Place(UUID taskId, String title, String placeText, java.math.BigDecimal lat, java.math.BigDecimal lng) {
    }

    Optional<Place> place(UUID taskId);
}
