package in.bhairavi.app.identity.domain;

/** Roles (PRD section 2). The role sets the maximum access; per-user rights narrow it. */
public enum Role {
    SUPER_ADMIN, ADMIN, MANAGER, EMPLOYEE;

    /** Roles a user of this role may create or manage. Only the Super Admin manages Admins. */
    public boolean canManage(Role other) {
        return switch (this) {
            case SUPER_ADMIN -> other != SUPER_ADMIN;
            case ADMIN -> other == MANAGER || other == EMPLOYEE;
            default -> false;
        };
    }
}
