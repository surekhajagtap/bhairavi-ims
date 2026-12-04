package in.bhairavi.app.identity.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import in.bhairavi.app.shared.jpa.BaseEntity;

/** Opaque refresh token, stored as a SHA-256 hash; rotated on every use (TRD section 3 Security). */
@Entity
@Table(name = "refresh_token")
public class RefreshToken extends BaseEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "token_hash", nullable = false, updatable = false)
    private String tokenHash;

    @Column(name = "device_id")
    private String deviceId;

    @Enumerated(EnumType.STRING)
    @Column(name = "client_type", nullable = false)
    private ClientType clientType;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "last_used_at", nullable = false)
    private Instant lastUsedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "replaced_by")
    private UUID replacedBy;

    protected RefreshToken() {
    }

    public RefreshToken(UUID userId, String tokenHash, String deviceId, ClientType clientType, Instant now,
            Instant expiresAt) {
        this.userId = userId;
        this.tokenHash = tokenHash;
        this.deviceId = deviceId;
        this.clientType = clientType;
        this.lastUsedAt = now;
        this.expiresAt = expiresAt;
    }

    public void revoke(Instant at, UUID replacedBy) {
        if (this.revokedAt == null) {
            this.revokedAt = at;
            this.replacedBy = replacedBy;
        }
    }

    public boolean isRevoked() {
        return revokedAt != null;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public ClientType getClientType() {
        return clientType;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getLastUsedAt() {
        return lastUsedAt;
    }
}
