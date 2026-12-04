package in.bhairavi.app.identity.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import in.bhairavi.app.identity.application.PermissionService;
import in.bhairavi.app.identity.domain.AppUser;
import in.bhairavi.app.identity.domain.Role;
import in.bhairavi.app.shared.security.DataScope;

final class UserDtos {

    private UserDtos() {
    }

    record CreateUserRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank String mobile,
            @NotBlank @Email @Size(max = 254) String email, // OTP goes by email in R1, so every user needs one
            @NotNull Role role,
            UUID reportsTo,
            @NotBlank @Size(min = 8, max = 200) String password) {
    }

    record UpdateUserRequest(
            @NotBlank @Size(max = 120) String name,
            @NotBlank String mobile,
            @NotBlank @Email @Size(max = 254) String email,
            UUID reportsTo) {
    }

    record PermissionItem(@NotBlank String code, DataScope scope) {
        PermissionService.Granted toGranted() {
            return new PermissionService.Granted(code, scope);
        }
    }

    record SetPermissionsRequest(@NotNull List<@Valid PermissionItem> permissions) {
    }

    record BulkPermissionsRequest(@NotEmpty List<@NotNull UUID> userIds,
            @NotNull List<@Valid PermissionItem> permissions) {
    }

    record BulkResult(int updated) {
    }

    record UserResponse(UUID id, String name, String mobile, String email, String role, UUID reportsTo,
            boolean active, Instant lastLoginAt, Instant createdAt) {

        static UserResponse of(AppUser u) {
            return new UserResponse(u.getId(), u.getName(), u.getMobile(), u.getEmail(), u.getRole().name(),
                    u.getReportsTo(), u.isActive(), u.getLastLoginAt(), u.getCreatedAt());
        }
    }

    record UserDetailResponse(UserResponse user, List<PermissionService.GridRow> permissions) {
    }
}
