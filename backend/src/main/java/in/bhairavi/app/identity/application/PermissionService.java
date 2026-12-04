package in.bhairavi.app.identity.application;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import in.bhairavi.app.identity.domain.AppUser;
import in.bhairavi.app.identity.domain.PermissionCatalog;
import in.bhairavi.app.identity.domain.PermissionCatalog.Grant;
import in.bhairavi.app.identity.domain.PermissionCatalog.Permission;
import in.bhairavi.app.identity.domain.Role;
import in.bhairavi.app.identity.domain.UserPermission;
import in.bhairavi.app.identity.infra.UserPermissionRepository;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.security.DataScope;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Per-user menu rights (AUTH-02, AUTH-03). The role is the ceiling; a user's rows narrow it. New users get every
 * permission their role ticks by default. The Super Admin always has everything.
 */
@Service
public class PermissionService {

    public record Granted(String code, DataScope scope) {
    }

    /** One row of the rights grid for a role, with the user's current state. */
    public record GridRow(String code, String module, String label, boolean scoped, DataScope maxScope,
            boolean defaultOn, boolean granted, DataScope scope) {
    }

    private final UserPermissionRepository repository;

    PermissionService(UserPermissionRepository repository) {
        this.repository = repository;
    }

    /** What the user can actually do now. */
    @Transactional(readOnly = true)
    public List<Granted> effective(AppUser user) {
        if (user.getRole() == Role.SUPER_ADMIN) {
            return PermissionCatalog.all().stream().map(p -> new Granted(p.code(), DataScope.ALL)).toList();
        }
        Map<String, Grant> allowed = PermissionCatalog.grantsFor(user.getRole());
        return repository.findByUserId(user.getId()).stream()
                .filter(p -> allowed.containsKey(p.getPermissionCode())) // ignore rows the role no longer allows
                .map(p -> new Granted(p.getPermissionCode(), clamp(p.getScope(), allowed.get(p.getPermissionCode()))))
                .toList();
    }

    @Transactional
    public void grantRoleDefaults(AppUser user) {
        PermissionCatalog.grantsFor(user.getRole()).forEach((code, grant) -> {
            if (grant.defaultOn()) {
                repository.save(new UserPermission(user.getId(), code, grant.maxScope()));
            }
        });
    }

    /** Replaces the user's rights with exactly {@code wanted}; each must be allowed by the user's role. */
    @Transactional
    public void replace(AppUser user, Collection<Granted> wanted) {
        Map<String, DataScope> target = validate(user.getRole(), wanted);
        Map<String, UserPermission> current = repository.findByUserId(user.getId()).stream()
                .collect(Collectors.toMap(UserPermission::getPermissionCode, Function.identity()));
        List<UserPermission> toDelete = new ArrayList<>();
        current.forEach((code, row) -> {
            DataScope scope = target.get(code);
            if (scope == null) {
                toDelete.add(row);
            } else if (row.getScope() != scope) {
                row.changeScope(scope);
            }
        });
        repository.deleteAll(toDelete);
        target.forEach((code, scope) -> {
            if (!current.containsKey(code)) {
                repository.save(new UserPermission(user.getId(), code, scope));
            }
        });
    }

    @Transactional(readOnly = true)
    public List<GridRow> grid(Role role, UUID userIdOrNull) {
        Map<String, DataScope> held = new LinkedHashMap<>();
        if (userIdOrNull != null) {
            repository.findByUserId(userIdOrNull).forEach(p -> held.put(p.getPermissionCode(), p.getScope()));
        }
        Map<String, Grant> allowed = PermissionCatalog.grantsFor(role);
        List<GridRow> rows = new ArrayList<>();
        for (Permission p : PermissionCatalog.all()) {
            Grant g = allowed.get(p.code());
            if (g == null) {
                continue;
            }
            boolean granted = role == Role.SUPER_ADMIN || held.containsKey(p.code());
            DataScope scope = granted ? clamp(held.getOrDefault(p.code(), g.maxScope()), g) : null;
            rows.add(new GridRow(p.code(), p.module(), p.label(), p.scoped(), g.maxScope(), g.defaultOn(), granted,
                    scope));
        }
        return rows;
    }

    private static Map<String, DataScope> validate(Role role, Collection<Granted> wanted) {
        Map<String, Grant> allowed = PermissionCatalog.grantsFor(role);
        Map<String, DataScope> result = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();
        for (Granted g : wanted) {
            Grant grant = allowed.get(g.code());
            if (grant == null) {
                throw ApiException.badRequest(IdentityErrors.PERMISSION_NOT_ALLOWED,
                        "Role " + role + " cannot hold " + g.code() + ".");
            }
            if (!seen.add(g.code())) {
                continue;
            }
            Permission p = PermissionCatalog.find(g.code()).orElseThrow();
            DataScope scope = p.scoped() ? (g.scope() == null ? grant.maxScope() : g.scope()) : DataScope.ALL;
            if (!grant.maxScope().covers(scope)) {
                throw ApiException.badRequest(IdentityErrors.PERMISSION_NOT_ALLOWED,
                        "Role " + role + " can hold " + g.code() + " only up to " + grant.maxScope() + ".");
            }
            result.put(g.code(), scope);
        }
        return result;
    }

    private static DataScope clamp(DataScope scope, Grant grant) {
        return grant.maxScope().covers(scope) ? scope : grant.maxScope();
    }
}
