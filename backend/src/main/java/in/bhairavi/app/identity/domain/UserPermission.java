package in.bhairavi.app.identity.domain;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import in.bhairavi.app.shared.audit.AuditedEntity;
import in.bhairavi.app.shared.security.DataScope;

@Entity
@Table(name = "user_permission")
public class UserPermission extends AuditedEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "permission_code", nullable = false, updatable = false)
    private String permissionCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DataScope scope;

    protected UserPermission() {
    }

    public UserPermission(UUID userId, String permissionCode, DataScope scope) {
        this.userId = userId;
        this.permissionCode = permissionCode;
        this.scope = scope;
    }

    public void changeScope(DataScope scope) {
        this.scope = scope;
    }

    @Override
    public String auditEntityType() {
        return "USER_PERMISSION";
    }

    @Override
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("userId", userId);
        s.put("permission", permissionCode);
        s.put("scope", scope);
        return s;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getPermissionCode() {
        return permissionCode;
    }

    public DataScope getScope() {
        return scope;
    }
}
