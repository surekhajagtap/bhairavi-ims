package in.bhairavi.app.identity.application;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import in.bhairavi.app.identity.IdentityFacade;
import in.bhairavi.app.identity.NewLogin;
import in.bhairavi.app.identity.UserSummary;
import in.bhairavi.app.identity.domain.AppUser;
import in.bhairavi.app.identity.domain.Role;
import in.bhairavi.app.identity.infra.AppUserRepository;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.security.AuthUser;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Users and their rights (AUTH-02, AUTH-03, AUTH-05). */
@Service
public class UserService implements IdentityFacade {

    public record NewUser(String name, String mobile, String email, Role role, UUID reportsTo, String password) {
    }

    public record ProfileChange(String name, String mobile, String email, UUID reportsTo) {
    }

    private final AppUserRepository users;
    private final PermissionService permissions;
    private final AuthService auth;
    private final PasswordEncoder passwordEncoder;

    UserService(AppUserRepository users, PermissionService permissions, AuthService auth,
            PasswordEncoder passwordEncoder) {
        this.users = users;
        this.permissions = permissions;
        this.auth = auth;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<AppUser> list() {
        return users.findAllActiveRecords();
    }

    @Transactional(readOnly = true)
    public AppUser get(UUID id) {
        return users.findById(id).filter(u -> u.getDeletedAt() == null)
                .orElseThrow(() -> ApiException.notFound(IdentityErrors.USER_NOT_FOUND, "User not found."));
    }

    @Transactional(readOnly = true)
    public MeView me(UUID userId) {
        return auth.me(get(userId));
    }

    /** Creates a login with the role's default rights. Only roles the actor may manage. */
    @Transactional
    public AppUser create(AuthUser actor, NewUser req) {
        requireCanManage(actor, req.role());
        String mobile = normalizeMobile(req.mobile());
        String email = req.email().trim();
        ensureUnique(mobile, email, null);
        UUID reportsTo = validReportsTo(req.reportsTo(), null);
        AppUser user = users.save(new AppUser(req.name().trim(), mobile, email,
                passwordEncoder.encode(req.password()), req.role(), reportsTo));
        permissions.grantRoleDefaults(user);
        return user;
    }

    /** Bootstraps the owner account on first start (no actor). */
    @Transactional
    public AppUser createSuperAdmin(String name, String mobile, String email, String password) {
        String normalized = normalizeMobile(mobile);
        ensureUnique(normalized, email.trim(), null);
        return users.save(new AppUser(name.trim(), normalized, email.trim(), passwordEncoder.encode(password),
                Role.SUPER_ADMIN, null));
    }

    @Transactional
    public AppUser update(AuthUser actor, UUID id, ProfileChange change) {
        AppUser user = get(id);
        if (!actor.userId().equals(id)) {
            requireCanManage(actor, user.getRole());
        }
        String mobile = normalizeMobile(change.mobile());
        String email = change.email().trim();
        ensureUnique(mobile, email, id);
        UUID reportsTo = user.getRole() == Role.SUPER_ADMIN ? null : validReportsTo(change.reportsTo(), id);
        user.updateProfile(change.name().trim(), mobile, email, reportsTo);
        return user;
    }

    @Transactional
    public void setPermissions(AuthUser actor, UUID id, Collection<PermissionService.Granted> wanted) {
        AppUser user = get(id);
        if (actor.userId().equals(id)) {
            throw ApiException.badRequest(IdentityErrors.CANNOT_CHANGE_SELF, "You cannot change your own rights.");
        }
        requireCanManage(actor, user.getRole());
        permissions.replace(user, wanted);
    }

    /** AUTH-03: same rights for several users at once; all or nothing. */
    @Transactional
    public int bulkSetPermissions(AuthUser actor, Collection<UUID> ids, Collection<PermissionService.Granted> wanted) {
        for (UUID id : ids) {
            setPermissions(actor, id, wanted);
        }
        return ids.size();
    }

    /** AUTH-05: a deactivated user cannot log in; their sessions end now. */
    @Transactional
    public AppUser deactivate(AuthUser actor, UUID id) {
        AppUser user = get(id);
        if (actor.userId().equals(id)) {
            throw ApiException.badRequest(IdentityErrors.CANNOT_CHANGE_SELF, "You cannot deactivate yourself.");
        }
        requireCanManage(actor, user.getRole());
        user.deactivate();
        auth.revokeAll(id);
        return user;
    }

    // ------------------------------------------------------------------------------------------ IdentityFacade

    @Override
    @Transactional(readOnly = true)
    public Optional<UserSummary> findUser(UUID userId) {
        return users.findById(userId).filter(u -> u.getDeletedAt() == null)
                .map(UserService::summary);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UUID> teamMemberIds(UUID managerId) {
        return users.findTeamIds(managerId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserSummary> usersWithPermission(String permissionCode) {
        return users.findAllActiveRecords().stream()
                .filter(AppUser::isActive)
                .filter(u -> permissions.effective(u).stream().anyMatch(g -> g.code().equals(permissionCode)))
                .map(UserService::summary)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserSummary> usersWithRoles(java.util.Set<String> roles) {
        return users.findAllActiveRecords().stream()
                .filter(AppUser::isActive)
                .map(UserService::summary)
                .filter(u -> roles.contains(u.role()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserSummary> listUsers() {
        return users.findAllActiveRecords().stream().map(UserService::summary).toList();
    }

    @Override
    @Transactional
    public UUID createLogin(AuthUser actor, NewLogin login) {
        Role role;
        try {
            role = Role.valueOf(login.role());
        } catch (IllegalArgumentException | NullPointerException e) {
            throw ApiException.badRequest(IdentityErrors.ROLE_NOT_ALLOWED, "Choose a role.");
        }
        return create(actor, new NewUser(login.name(), login.mobile(), login.email(), role, login.reportsTo(),
                login.password())).getId();
    }

    @Override
    @Transactional
    public void updateLogin(AuthUser actor, UUID userId, String name, String mobile, String email, UUID reportsTo) {
        update(actor, userId, new ProfileChange(name, mobile, email, reportsTo));
    }

    private static UserSummary summary(AppUser u) {
        return new UserSummary(u.getId(), u.getName(), u.getRole().name(), u.getEmail(), u.getReportsTo(),
                u.isActive(), u.getMobile(), u.getLastLoginAt());
    }

    // ------------------------------------------------------------------------------------------ rules

    private static void requireCanManage(AuthUser actor, Role target) {
        Role actorRole = Role.valueOf(actor.role());
        if (!actorRole.canManage(target)) {
            throw new ApiException(HttpStatus.FORBIDDEN, IdentityErrors.ROLE_NOT_ALLOWED,
                    "You cannot manage users with role " + target + ".");
        }
    }

    private static String normalizeMobile(String raw) {
        return Mobiles.normalize(raw).orElseThrow(() -> ApiException.badRequest(IdentityErrors.MOBILE_INVALID,
                "Enter a 10-digit Indian mobile number."));
    }

    private void ensureUnique(String mobile, String email, UUID self) {
        users.findByMobile(mobile).filter(u -> !u.getId().equals(self)).ifPresent(u -> {
            throw ApiException.conflict(IdentityErrors.MOBILE_TAKEN, "Another user has this mobile number.");
        });
        users.findByEmail(email).filter(u -> !u.getId().equals(self)).ifPresent(u -> {
            throw ApiException.conflict(IdentityErrors.EMAIL_TAKEN, "Another user has this email.");
        });
    }

    /** reportsTo must be an active Manager, Admin or Super Admin, and not the user themself. */
    private UUID validReportsTo(UUID reportsTo, UUID self) {
        if (reportsTo == null) {
            return null;
        }
        AppUser boss = users.findById(reportsTo).filter(u -> u.getDeletedAt() == null && u.isActive())
                .orElseThrow(() -> ApiException.badRequest(IdentityErrors.REPORTS_TO_INVALID,
                        "Reports-to user not found."));
        if (boss.getId().equals(self) || boss.getRole() == Role.EMPLOYEE) {
            throw ApiException.badRequest(IdentityErrors.REPORTS_TO_INVALID,
                    "Reports-to must be a Manager, Admin or Super Admin.");
        }
        return boss.getId();
    }
}
