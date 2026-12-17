package in.bhairavi.app.identity.domain;

import static in.bhairavi.app.shared.security.DataScope.ALL;
import static in.bhairavi.app.shared.security.DataScope.OWN;
import static in.bhairavi.app.shared.security.DataScope.TEAM;

import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import in.bhairavi.app.shared.security.DataScope;

/**
 * Permission codes {@code MODULE:ACTION} for Release 1 and what each role may hold (PRD section 2, AUTH-02).
 * <p>
 * Each role grant has a maximum scope and whether it is ticked by default for a new user. PRD "If granted" items are
 * in the role's maximum but start unticked. Draft for owner review: see docs/permissions.md.
 */
public final class PermissionCatalog {

    /** A permission code with its menu group and whether it is filtered by data scope. */
    public record Permission(String code, String module, String label, boolean scoped) {
    }

    /** What a role may hold for one permission. */
    public record Grant(DataScope maxScope, boolean defaultOn) {
    }

    private static final Map<String, Permission> PERMISSIONS = new LinkedHashMap<>();
    private static final Map<Role, Map<String, Grant>> ROLE_GRANTS = new EnumMap<>(Role.class);

    // --- Users and rights (AUTH-02, AUTH-03, AUTH-05) ---
    public static final String USER_VIEW = def("USER:VIEW", "Users", "See users", false);
    public static final String USER_CREATE = def("USER:CREATE", "Users", "Create users", false);
    public static final String USER_EDIT = def("USER:EDIT", "Users", "Edit users", false);
    public static final String USER_PERMISSIONS = def("USER:PERMISSIONS", "Users", "Set menu rights", false);
    public static final String USER_DEACTIVATE = def("USER:DEACTIVATE", "Users", "Deactivate users", false);
    // --- Employees (EMP-01..03) ---
    public static final String EMPLOYEE_VIEW = def("EMPLOYEE:VIEW", "Employees", "See employees", false);
    public static final String EMPLOYEE_CREATE = def("EMPLOYEE:CREATE", "Employees", "Create employees", false);
    public static final String EMPLOYEE_EDIT = def("EMPLOYEE:EDIT", "Employees", "Edit employees", false);
    public static final String EMPLOYEE_SALARY = def("EMPLOYEE:SALARY_VIEW", "Employees", "See salaries", false);
    // --- Investors (INVR) ---
    public static final String INVESTOR_VIEW = def("INVESTOR:VIEW", "Investors", "See investors", true);
    public static final String INVESTOR_CREATE = def("INVESTOR:CREATE", "Investors", "Create investors", false);
    public static final String INVESTOR_EDIT = def("INVESTOR:EDIT", "Investors", "Edit investors", true);
    public static final String INVESTOR_DELETE = def("INVESTOR:DELETE", "Investors", "Delete investors", false);
    // --- Investments (INVT) ---
    public static final String INVESTMENT_VIEW = def("INVESTMENT:VIEW", "Investments", "See investments", true);
    public static final String INVESTMENT_CREATE = def("INVESTMENT:CREATE", "Investments", "Create investments", false);
    public static final String INVESTMENT_EDIT = def("INVESTMENT:EDIT", "Investments", "Edit investments", true);
    public static final String INVESTMENT_DELETE = def("INVESTMENT:DELETE", "Investments", "Cancel investments", false);
    public static final String INVESTMENT_OVERRIDE_RETURN = def("INVESTMENT:OVERRIDE_RETURN", "Investments",
            "Change calculated return", false);
    /** Owner, 7 Dec 2026: staff investments need Admin / Super Admin approval; they activate their own directly. */
    public static final String INVESTMENT_ACTIVATE = def("INVESTMENT:ACTIVATE", "Investments",
            "Approve / activate investments", false);
    // --- Payouts (PAY) ---
    public static final String PAYOUT_VIEW = def("PAYOUT:VIEW", "Payouts", "See payouts", true);
    public static final String PAYOUT_MARK_PAID = def("PAYOUT:MARK_PAID", "Payouts", "Mark payouts paid", false);
    // --- Cheque register (CHQ) ---
    public static final String CHEQUE_VIEW = def("CHEQUE:VIEW", "Cheques", "See cheque register", false);
    public static final String CHEQUE_MANAGE = def("CHEQUE:MANAGE", "Cheques", "Bank accounts and cheque books", false);
    public static final String CHEQUE_ISSUE = def("CHEQUE:ISSUE", "Cheques", "Issue cheque leaves", false);
    public static final String CHEQUE_EDIT = def("CHEQUE:EDIT", "Cheques", "Change cheque status", false);
    public static final String CHEQUE_EXPORT = def("CHEQUE:EXPORT", "Cheques", "Export cheque register", false);
    // --- To-dos (TASK) ---
    public static final String TASK_VIEW = def("TASK:VIEW", "To-dos", "See to-dos", true);
    public static final String TASK_CREATE = def("TASK:CREATE", "To-dos", "Create own to-dos", false);
    public static final String TASK_ASSIGN = def("TASK:ASSIGN", "To-dos", "Assign to-dos to others", true);
    public static final String TASK_EDIT = def("TASK:EDIT", "To-dos", "Update to-dos", true);
    // --- Attendance (ATT) ---
    public static final String ATTENDANCE_MARK = def("ATTENDANCE:MARK", "Attendance", "Mark own attendance", false);
    public static final String ATTENDANCE_VIEW = def("ATTENDANCE:VIEW", "Attendance", "See attendance", true);
    /** Routes of staff phones (location tracking, ADR-005): Super Admin and Admin only (owner, 16 Dec 2026). */
    public static final String LOCATION_VIEW = def("LOCATION:VIEW", "Attendance", "See staff locations and routes", false);
    // --- Reports ---
    public static final String REPORT_VIEW = def("REPORT:VIEW", "Reports", "See reports", true);
    // --- Settings (ATT-01, LV-03, NTF-03) ---
    public static final String SETTINGS_VIEW = def("SETTINGS:VIEW", "Settings", "See settings", false);
    public static final String SETTINGS_EDIT = def("SETTINGS:EDIT", "Settings", "Change settings and holidays", false);
    /** Excel import of existing records – Super Admin only (owner, 15 Dec 2026). */
    public static final String IMPORT_RUN = def("IMPORT:RUN", "Settings", "Import existing records from Excel", false);
    // --- Activity log (AUD-03) ---
    public static final String AUDIT_VIEW = def("AUDIT:VIEW", "Activity log", "See activity log", false);
    // --- Cross-cutting ---
    public static final String FILE_UPLOAD = def("FILE:UPLOAD", "Files", "Upload files", false);
    public static final String FILE_VIEW = def("FILE:VIEW", "Files", "Open files", false);
    public static final String PII_VIEW = def("PII:VIEW", "Privacy", "See full Aadhaar / PAN / account numbers", false);
    public static final String NOTIFICATION_VIEW = def("NOTIFICATION:VIEW", "Alerts", "Receive and read alerts", false);

    static {
        // Super Admin (owner): everything.
        for (String code : PERMISSIONS.keySet()) {
            grant(Role.SUPER_ADMIN, code, ALL, true);
        }

        // Admin (office head)
        grant(Role.ADMIN, USER_VIEW, ALL, false);          // "Add employees, set menu rights: if granted"
        grant(Role.ADMIN, USER_CREATE, ALL, false);
        grant(Role.ADMIN, USER_EDIT, ALL, false);
        grant(Role.ADMIN, USER_PERMISSIONS, ALL, false);
        grant(Role.ADMIN, EMPLOYEE_VIEW, ALL, true);       // EMP-03 Admin list of employees with salary
        grant(Role.ADMIN, EMPLOYEE_SALARY, ALL, true);
        grant(Role.ADMIN, EMPLOYEE_CREATE, ALL, false);
        grant(Role.ADMIN, EMPLOYEE_EDIT, ALL, false);
        all(Role.ADMIN, ALL, true, INVESTOR_VIEW, INVESTOR_CREATE, INVESTOR_EDIT, INVESTOR_DELETE,
                INVESTMENT_VIEW, INVESTMENT_CREATE, INVESTMENT_EDIT, INVESTMENT_DELETE, INVESTMENT_OVERRIDE_RETURN,
                INVESTMENT_ACTIVATE,
                PAYOUT_VIEW, PAYOUT_MARK_PAID,
                CHEQUE_VIEW, CHEQUE_MANAGE, CHEQUE_ISSUE, CHEQUE_EDIT, CHEQUE_EXPORT,
                TASK_VIEW, TASK_CREATE, TASK_ASSIGN, TASK_EDIT,
                ATTENDANCE_MARK, ATTENDANCE_VIEW, LOCATION_VIEW, REPORT_VIEW, SETTINGS_VIEW,
                FILE_UPLOAD, FILE_VIEW, PII_VIEW, NOTIFICATION_VIEW);

        // Manager (team lead): own + team
        all(Role.MANAGER, TEAM, true, INVESTOR_VIEW, INVESTOR_EDIT, INVESTMENT_VIEW, INVESTMENT_EDIT,
                PAYOUT_VIEW, TASK_VIEW, TASK_ASSIGN, TASK_EDIT, ATTENDANCE_VIEW, REPORT_VIEW);
        all(Role.MANAGER, ALL, true, INVESTOR_CREATE, INVESTMENT_CREATE, TASK_CREATE, ATTENDANCE_MARK,
                FILE_UPLOAD, FILE_VIEW, NOTIFICATION_VIEW);
        grant(Role.MANAGER, PAYOUT_MARK_PAID, ALL, false);

        // Employee (office staff): own records; investor/investment work only if granted
        all(Role.EMPLOYEE, OWN, false, INVESTOR_VIEW, INVESTOR_EDIT, INVESTMENT_VIEW, INVESTMENT_EDIT, PAYOUT_VIEW);
        all(Role.EMPLOYEE, ALL, false, INVESTOR_CREATE, INVESTMENT_CREATE, PAYOUT_MARK_PAID);
        all(Role.EMPLOYEE, OWN, true, TASK_VIEW, TASK_EDIT, ATTENDANCE_VIEW);
        all(Role.EMPLOYEE, ALL, true, TASK_CREATE, ATTENDANCE_MARK, FILE_UPLOAD, FILE_VIEW, NOTIFICATION_VIEW);
    }

    private PermissionCatalog() {
    }

    public static List<Permission> all() {
        return List.copyOf(PERMISSIONS.values());
    }

    public static Optional<Permission> find(String code) {
        return Optional.ofNullable(PERMISSIONS.get(code));
    }

    /** Everything a role may hold, with max scope and default tick. */
    public static Map<String, Grant> grantsFor(Role role) {
        return Collections.unmodifiableMap(ROLE_GRANTS.getOrDefault(role, Map.of()));
    }

    public static Optional<Grant> grant(Role role, String code) {
        return Optional.ofNullable(grantsFor(role).get(code));
    }

    private static String def(String code, String module, String label, boolean scoped) {
        PERMISSIONS.put(code, new Permission(code, module, label, scoped));
        return code;
    }

    private static void grant(Role role, String code, DataScope maxScope, boolean defaultOn) {
        Permission p = PERMISSIONS.get(code);
        if (p == null) {
            throw new IllegalStateException("Unknown permission " + code);
        }
        ROLE_GRANTS.computeIfAbsent(role, r -> new LinkedHashMap<>())
                .put(code, new Grant(p.scoped() ? maxScope : ALL, defaultOn));
    }

    private static void all(Role role, DataScope maxScope, boolean defaultOn, String... codes) {
        for (String code : codes) {
            grant(role, code, maxScope, defaultOn);
        }
    }
}
