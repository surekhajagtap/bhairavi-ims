package in.bhairavi.app.shared.security;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The authenticated staff user, built from the access token. Modules use {@link #scopeOf(String)} to filter
 * queries by data scope (OWN / TEAM / ALL).
 */
public record AuthUser(UUID userId, String name, String role, Set<String> permissions,
        Map<String, DataScope> scopes) implements ActorPrincipal {

    public boolean has(String permission) {
        return permissions.contains(permission);
    }

    /** Scope of a held permission; ALL when the permission is not scoped. Empty if not held. */
    public Optional<DataScope> scopeOf(String permission) {
        if (!has(permission)) {
            return Optional.empty();
        }
        return Optional.of(scopes.getOrDefault(permission, DataScope.ALL));
    }
}
