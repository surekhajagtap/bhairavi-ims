package in.bhairavi.app.identity.application;

import java.util.List;
import java.util.UUID;

import in.bhairavi.app.identity.domain.Menu;

/** {@code GET /me}: profile, role, permissions and menu (TRD section 5). */
public record MeView(UUID id, String name, String mobile, String email, String role, UUID reportsTo,
        List<PermissionService.Granted> permissions, List<Menu.Item> menu) {
}
