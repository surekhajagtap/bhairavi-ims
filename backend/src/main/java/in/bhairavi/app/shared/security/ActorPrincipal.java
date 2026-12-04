package in.bhairavi.app.shared.security;

import java.util.UUID;

/** Implemented by the authenticated principal (identity module, step 3) so other modules can read the user id. */
public interface ActorPrincipal {

    UUID userId();
}
