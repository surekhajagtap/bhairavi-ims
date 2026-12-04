package in.bhairavi.app.identity.domain;

import java.util.Collection;
import java.util.List;

/** Web/mobile menu entries (R1) and the permission that shows each one. */
public final class Menu {

    public record Item(String key, String label, String requires) {
    }

    private static final List<Item> ITEMS = List.of(
            new Item("home", "Home", null),
            new Item("investors", "Investors", PermissionCatalog.INVESTOR_VIEW),
            new Item("investments", "Investments", PermissionCatalog.INVESTMENT_VIEW),
            new Item("payouts", "Payouts", PermissionCatalog.PAYOUT_VIEW),
            new Item("cheques", "Cheque register", PermissionCatalog.CHEQUE_VIEW),
            new Item("tasks", "To-dos", PermissionCatalog.TASK_VIEW),
            new Item("attendance", "Attendance", PermissionCatalog.ATTENDANCE_VIEW),
            new Item("employees", "Employees", PermissionCatalog.EMPLOYEE_VIEW),
            new Item("users", "Users and rights", PermissionCatalog.USER_VIEW),
            new Item("reports", "Reports", PermissionCatalog.REPORT_VIEW),
            new Item("settings", "Settings", PermissionCatalog.SETTINGS_VIEW),
            new Item("audit", "Activity log", PermissionCatalog.AUDIT_VIEW));

    private Menu() {
    }

    public static List<Item> visibleWith(Collection<String> permissions) {
        return ITEMS.stream().filter(i -> i.requires() == null || permissions.contains(i.requires())).toList();
    }
}
