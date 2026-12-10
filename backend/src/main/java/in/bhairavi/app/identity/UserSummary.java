package in.bhairavi.app.identity;

import java.time.Instant;
import java.util.UUID;

/** A user as other modules see it (no password hash, no rights). */
public record UserSummary(UUID id, String name, String role, String email, UUID reportsTo, boolean active,
        String mobile, Instant lastLoginAt) {
}
