package in.bhairavi.app.identity.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import in.bhairavi.app.shared.jpa.BaseEntity;

/** A one-time code sent by email (R1) for a login from a new device. 6 digits, 5 minutes, 5 attempts. */
@Entity
@Table(name = "otp_challenge")
public class OtpChallenge extends BaseEntity {

    public static final int MAX_ATTEMPTS = 5;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "device_id")
    private String deviceId;

    @Column(name = "code_hash", nullable = false, updatable = false)
    private String codeHash;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    protected OtpChallenge() {
    }

    public OtpChallenge(UUID userId, String deviceId, String codeHash, Instant expiresAt) {
        this.userId = userId;
        this.deviceId = deviceId;
        this.codeHash = codeHash;
        this.expiresAt = expiresAt;
    }

    public boolean isUsable(Instant now) {
        return consumedAt == null && attempts < MAX_ATTEMPTS && now.isBefore(expiresAt);
    }

    public void countAttempt() {
        attempts++;
    }

    public void consume(Instant at) {
        consumedAt = at;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public String getCodeHash() {
        return codeHash;
    }
}
