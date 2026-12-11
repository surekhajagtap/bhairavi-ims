package in.bhairavi.app.identity;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Public API of the identity module. */
public interface IdentityFacade {

    Optional<UserSummary> findUser(UUID userId);

    /** Ids of users whose reportsTo is this manager (PRD section 2: Manager's team). */
    List<UUID> teamMemberIds(UUID managerId);

    /** Active users who hold this permission now (Super Admin always). Used to address alerts, e.g. approvers. */
    List<UserSummary> usersWithPermission(String permissionCode);

    /** Active users with one of these roles (e.g. ADMIN, SUPER_ADMIN), used to address reminders. */
    List<UserSummary> usersWithRoles(java.util.Set<String> roles);

    /** All users that are not deleted (active and inactive), by name. */
    List<UserSummary> listUsers();

    /**
     * Creates a login with the role's default rights. The actor may only create roles they manage (same rules as
     * POST /users); errors are the identity module's (MOBILE_TAKEN, EMAIL_TAKEN, ROLE_NOT_ALLOWED, …).
     */
    UUID createLogin(in.bhairavi.app.shared.security.AuthUser actor, NewLogin login);

    /** Changes name, mobile, email and reports-to of a login, with the same rules as PATCH /users/{id}. */
    void updateLogin(in.bhairavi.app.shared.security.AuthUser actor, UUID userId, String name, String mobile,
            String email, UUID reportsTo);
}
