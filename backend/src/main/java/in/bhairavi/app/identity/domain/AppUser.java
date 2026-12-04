package in.bhairavi.app.identity.domain;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import in.bhairavi.app.shared.audit.AuditedEntity;

@Entity
@Table(name = "app_user")
public class AppUser extends AuditedEntity {

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String mobile;

    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @Column(name = "reports_to")
    private UUID reportsTo;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected AppUser() {
    }

    public AppUser(String name, String mobile, String email, String passwordHash, Role role, UUID reportsTo) {
        this.name = name;
        this.mobile = mobile;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.reportsTo = reportsTo;
    }

    public void updateProfile(String name, String mobile, String email, UUID reportsTo) {
        this.name = name;
        this.mobile = mobile;
        this.email = email;
        this.reportsTo = reportsTo;
    }

    public void deactivate() {
        this.active = false;
    }

    public void recordLogin(Instant at) {
        this.lastLoginAt = at;
    }

    @Override
    public String auditEntityType() {
        return "USER";
    }

    @Override
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("name", name);
        s.put("mobile", mobile);
        s.put("email", email);
        s.put("role", role);
        s.put("reportsTo", reportsTo);
        s.put("active", active);
        s.put("deletedAt", deletedAt);
        return s; // never the password hash; last login is recorded as LOGIN entries instead
    }

    public String getName() {
        return name;
    }

    public String getMobile() {
        return mobile;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public UUID getReportsTo() {
        return reportsTo;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getLastLoginAt() {
        return lastLoginAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}
