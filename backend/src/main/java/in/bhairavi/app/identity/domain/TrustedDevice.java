package in.bhairavi.app.identity.domain;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import in.bhairavi.app.shared.audit.AuditedEntity;

/** A device that passed OTP for a user; later logins from it skip OTP (AUTH-01). */
@Entity
@Table(name = "trusted_device")
public class TrustedDevice extends AuditedEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "device_id", nullable = false, updatable = false)
    private String deviceId;

    private String label;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    protected TrustedDevice() {
    }

    public TrustedDevice(UUID userId, String deviceId, String label, Instant now) {
        this.userId = userId;
        this.deviceId = deviceId;
        this.label = label;
        this.lastSeenAt = now;
    }

    public void seen(Instant at) {
        this.lastSeenAt = at;
    }

    public void reinstate(String label, Instant at) {
        this.revokedAt = null;
        this.label = label;
        this.lastSeenAt = at;
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    @Override
    public String auditEntityType() {
        return "TRUSTED_DEVICE";
    }

    @Override
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("userId", userId);
        s.put("deviceId", deviceId);
        s.put("label", label);
        s.put("revokedAt", revokedAt);
        return s; // lastSeenAt left out so routine logins do not create UPDATE entries
    }
}
