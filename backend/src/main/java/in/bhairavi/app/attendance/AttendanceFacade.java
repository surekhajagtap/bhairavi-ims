package in.bhairavi.app.attendance;

import java.time.Instant;
import java.util.UUID;

/** Public API of the attendance module. */
public interface AttendanceFacade {

    /** Was the person checked in (in the office or out on duty) at this moment – after check-in, before check-out? */
    boolean presentAt(UUID userId, Instant at);
}
