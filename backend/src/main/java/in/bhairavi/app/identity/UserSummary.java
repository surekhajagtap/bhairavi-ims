package in.bhairavi.app.identity;

import java.util.UUID;

public record UserSummary(UUID id, String name, String role, String email, UUID reportsTo, boolean active) {
}
