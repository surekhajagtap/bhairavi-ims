package in.bhairavi.app.shared.security;

import java.util.Optional;
import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** The logged-in user, if any. Empty for system jobs and anonymous requests. */
public final class CurrentActor {

    private CurrentActor() {
    }

    public static Optional<UUID> userId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof ActorPrincipal principal) {
            return Optional.of(principal.userId());
        }
        return Optional.empty();
    }
}
