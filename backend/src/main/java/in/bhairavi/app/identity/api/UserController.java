package in.bhairavi.app.identity.api;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;

import in.bhairavi.app.identity.api.UserDtos.BulkPermissionsRequest;
import in.bhairavi.app.identity.api.UserDtos.BulkResult;
import in.bhairavi.app.identity.api.UserDtos.CreateUserRequest;
import in.bhairavi.app.identity.api.UserDtos.PermissionItem;
import in.bhairavi.app.identity.api.UserDtos.SetPermissionsRequest;
import in.bhairavi.app.identity.api.UserDtos.UpdateUserRequest;
import in.bhairavi.app.identity.api.UserDtos.UserDetailResponse;
import in.bhairavi.app.identity.api.UserDtos.UserResponse;
import in.bhairavi.app.identity.application.MeView;
import in.bhairavi.app.identity.application.PermissionService;
import in.bhairavi.app.identity.application.UserService;
import in.bhairavi.app.identity.domain.AppUser;
import in.bhairavi.app.identity.domain.Role;
import in.bhairavi.app.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Users")
class UserController {

    private final UserService users;
    private final PermissionService permissions;

    UserController(UserService users, PermissionService permissions) {
        this.users = users;
        this.permissions = permissions;
    }

    @Operation(summary = "My profile, role, permissions and menu")
    @GetMapping("/me")
    @PreAuthorize("isAuthenticated()") // every logged-in user may read their own profile
    MeView me() {
        return users.me(CurrentUser.require().userId());
    }

    @GetMapping("/users")
    @PreAuthorize("hasAuthority('USER:VIEW')")
    List<UserResponse> list() {
        return users.list().stream().map(UserResponse::of).toList();
    }

    @PostMapping("/users")
    @PreAuthorize("hasAuthority('USER:CREATE')")
    ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest req) {
        AppUser u = users.create(CurrentUser.require(), new UserService.NewUser(req.name(), req.mobile(), req.email(),
                req.role(), req.reportsTo(), req.password()));
        return ResponseEntity.created(URI.create("/api/v1/users/" + u.getId())).body(UserResponse.of(u));
    }

    @Operation(summary = "User with the rights grid for their role")
    @GetMapping("/users/{id}")
    @PreAuthorize("hasAuthority('USER:VIEW')")
    UserDetailResponse get(@PathVariable UUID id) {
        AppUser u = users.get(id);
        return new UserDetailResponse(UserResponse.of(u), permissions.grid(u.getRole(), u.getId()));
    }

    @PatchMapping("/users/{id}")
    @PreAuthorize("hasAuthority('USER:EDIT')")
    UserResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest req) {
        return UserResponse.of(users.update(CurrentUser.require(), id,
                new UserService.ProfileChange(req.name(), req.mobile(), req.email(), req.reportsTo())));
    }

    @Operation(summary = "Replace a user's rights (AUTH-02)")
    @PutMapping("/users/{id}/permissions")
    @PreAuthorize("hasAuthority('USER:PERMISSIONS')")
    UserDetailResponse setPermissions(@PathVariable UUID id, @Valid @RequestBody SetPermissionsRequest req) {
        users.setPermissions(CurrentUser.require(), id,
                req.permissions().stream().map(PermissionItem::toGranted).toList());
        return get(id);
    }

    @Operation(summary = "Apply the same rights to several users (AUTH-03)")
    @PostMapping("/users/permissions/bulk")
    @PreAuthorize("hasAuthority('USER:PERMISSIONS')")
    BulkResult bulk(@Valid @RequestBody BulkPermissionsRequest req) {
        return new BulkResult(users.bulkSetPermissions(CurrentUser.require(), req.userIds(),
                req.permissions().stream().map(PermissionItem::toGranted).toList()));
    }

    @Operation(summary = "Deactivate a user; they can no longer log in (AUTH-05)")
    @PostMapping("/users/{id}/deactivate")
    @PreAuthorize("hasAuthority('USER:DEACTIVATE')")
    UserResponse deactivate(@PathVariable UUID id) {
        return UserResponse.of(users.deactivate(CurrentUser.require(), id));
    }

    @Operation(summary = "Rights grid for a role, ticked by role defaults (for new users and bulk apply)")
    @GetMapping("/permissions/catalog")
    @PreAuthorize("hasAuthority('USER:VIEW')")
    List<PermissionService.GridRow> catalog(@RequestParam Role role) {
        return permissions.grid(role, null).stream()
                .map(r -> new PermissionService.GridRow(r.code(), r.module(), r.label(), r.scoped(), r.maxScope(),
                        r.defaultOn(), r.defaultOn(), r.defaultOn() ? r.maxScope() : null))
                .toList();
    }
}
