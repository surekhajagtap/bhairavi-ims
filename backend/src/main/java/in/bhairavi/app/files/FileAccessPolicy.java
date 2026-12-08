package in.bhairavi.app.files;

import java.util.UUID;

import in.bhairavi.app.shared.security.AuthUser;

/**
 * Lets the module that owns an entity decide who may open its files (e.g. investor documents follow the investor's
 * OWN / TEAM / ALL scope). Files linked to an entity type without a policy need only FILE:VIEW.
 */
public interface FileAccessPolicy {

    /** Entity type this policy covers, e.g. "INVESTOR". */
    String entityType();

    boolean canView(AuthUser user, UUID entityId);
}
