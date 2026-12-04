package in.bhairavi.app.identity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Public API of the identity module. */
public interface IdentityFacade {

    Optional<UserSummary> findUser(UUID userId);

    /** Ids of users whose reportsTo is this manager (PRD section 2: Manager's team). */
    List<UUID> teamMemberIds(UUID managerId);
}
