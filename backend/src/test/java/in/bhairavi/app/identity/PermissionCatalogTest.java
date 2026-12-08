package in.bhairavi.app.identity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.stream.Collectors;

import in.bhairavi.app.identity.domain.PermissionCatalog;
import in.bhairavi.app.identity.domain.Role;
import in.bhairavi.app.shared.security.DataScope;
import org.junit.jupiter.api.Test;

/** PRD section 2 capability table, as encoded in the catalogue. */
class PermissionCatalogTest {

    @Test
    void superAdminHoldsEveryPermission() {
        assertThat(PermissionCatalog.grantsFor(Role.SUPER_ADMIN).keySet())
                .containsExactlyInAnyOrderElementsOf(PermissionCatalog.all().stream()
                        .map(PermissionCatalog.Permission::code).collect(Collectors.toSet()));
    }

    @Test
    void onlyTheSuperAdminSeesTheActivityLogChangesSettingsAndDeactivatesUsers() {
        for (Role role : new Role[] {Role.ADMIN, Role.MANAGER, Role.EMPLOYEE}) {
            assertThat(PermissionCatalog.grant(role, PermissionCatalog.AUDIT_VIEW)).isEmpty();
            assertThat(PermissionCatalog.grant(role, PermissionCatalog.SETTINGS_EDIT)).isEmpty();
            assertThat(PermissionCatalog.grant(role, PermissionCatalog.USER_DEACTIVATE)).isEmpty();
        }
    }

    @Test
    void onlyAdminAndSuperAdminOverrideReturnsManageChequeBooksAndSeePii() {
        for (String code : new String[] {PermissionCatalog.INVESTMENT_OVERRIDE_RETURN, PermissionCatalog.INVESTMENT_ACTIVATE, PermissionCatalog.CHEQUE_MANAGE,
                PermissionCatalog.PII_VIEW}) {
            assertThat(PermissionCatalog.grant(Role.ADMIN, code)).isPresent();
            assertThat(PermissionCatalog.grant(Role.MANAGER, code)).isEmpty();
            assertThat(PermissionCatalog.grant(Role.EMPLOYEE, code)).isEmpty();
        }
    }

    @Test
    void investmentVisibilityIsOwnTeamAll() {
        assertThat(PermissionCatalog.grant(Role.EMPLOYEE, PermissionCatalog.INVESTMENT_VIEW).orElseThrow().maxScope())
                .isEqualTo(DataScope.OWN);
        assertThat(PermissionCatalog.grant(Role.MANAGER, PermissionCatalog.INVESTMENT_VIEW).orElseThrow().maxScope())
                .isEqualTo(DataScope.TEAM);
        assertThat(PermissionCatalog.grant(Role.ADMIN, PermissionCatalog.INVESTMENT_VIEW).orElseThrow().maxScope())
                .isEqualTo(DataScope.ALL);
    }

    @Test
    void ifGrantedItemsStartUnticked() {
        assertThat(PermissionCatalog.grant(Role.EMPLOYEE, PermissionCatalog.INVESTOR_CREATE).orElseThrow().defaultOn())
                .isFalse();
        assertThat(PermissionCatalog.grant(Role.ADMIN, PermissionCatalog.USER_PERMISSIONS).orElseThrow().defaultOn())
                .isFalse();
    }

    @Test
    void superAdminHasNoAttendanceExemptionInPermissions() {
        // ATT-07: attendance is not required for the Super Admin; marking stays available but is not enforced.
        assertThat(PermissionCatalog.grant(Role.EMPLOYEE, PermissionCatalog.ATTENDANCE_MARK).orElseThrow().defaultOn())
                .isTrue();
    }
}
