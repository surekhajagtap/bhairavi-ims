package in.bhairavi.app.identity;

import java.util.UUID;

/** A new staff login (used by the employees module, EMP-01). Role is SUPER_ADMIN / ADMIN / MANAGER / EMPLOYEE. */
public record NewLogin(String name, String mobile, String email, String role, UUID reportsTo, String password) {
}
