package in.bhairavi.app.identity.application;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.SecretKey;

import in.bhairavi.app.audit.AuditFacade;
import in.bhairavi.app.identity.domain.AppUser;
import in.bhairavi.app.identity.domain.ClientType;
import in.bhairavi.app.identity.domain.Menu;
import in.bhairavi.app.identity.domain.OtpChallenge;
import in.bhairavi.app.identity.domain.RefreshToken;
import in.bhairavi.app.identity.domain.TrustedDevice;
import in.bhairavi.app.identity.infra.AccessTokenIssuer;
import in.bhairavi.app.identity.infra.AppUserRepository;
import in.bhairavi.app.identity.infra.IdentityProperties;
import in.bhairavi.app.identity.infra.LoginRateLimiter;
import in.bhairavi.app.identity.infra.OtpChallengeRepository;
import in.bhairavi.app.identity.infra.OtpSender;
import in.bhairavi.app.identity.infra.RefreshTokenRepository;
import in.bhairavi.app.identity.infra.TrustedDeviceRepository;
import in.bhairavi.app.shared.context.RequestMeta;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.security.DataScope;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Login with mobile/email + password; email OTP on a new device; JWT access token plus a rotating refresh token
 * (AUTH-01, AUTH-04, AUTH-05, NFR-03).
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    public record Session(String accessToken, Instant accessTokenExpiresAt, String refreshToken,
            Instant refreshTokenExpiresAt, ClientType clientType, MeView user) {
    }

    /** Either a session, or an OTP challenge to complete first. */
    public record LoginResult(Session session, UUID otpChallengeId, String otpSentTo) {
        public boolean otpRequired() {
            return session == null;
        }
    }

    private final AppUserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final TrustedDeviceRepository devices;
    private final OtpChallengeRepository otps;
    private final PermissionService permissions;
    private final PasswordEncoder passwordEncoder;
    private final AccessTokenIssuer tokenIssuer;
    private final LoginRateLimiter rateLimiter;
    private final OtpSender otpSender;
    private final AuditFacade audit;
    private final IdentityProperties props;
    private final SecretKey otpKey;
    private final Clock clock;
    /** Compared against when the login name is unknown, so timing does not reveal which users exist. */
    private final String dummyHash;

    AuthService(AppUserRepository users, RefreshTokenRepository refreshTokens, TrustedDeviceRepository devices,
            OtpChallengeRepository otps, PermissionService permissions, PasswordEncoder passwordEncoder,
            AccessTokenIssuer tokenIssuer, LoginRateLimiter rateLimiter, OtpSender otpSender, AuditFacade audit,
            IdentityProperties props, SecretKey jwtKey, Clock clock) {
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.devices = devices;
        this.otps = otps;
        this.permissions = permissions;
        this.passwordEncoder = passwordEncoder;
        this.tokenIssuer = tokenIssuer;
        this.rateLimiter = rateLimiter;
        this.otpSender = otpSender;
        this.audit = audit;
        this.props = props;
        this.otpKey = jwtKey;
        this.clock = clock;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    // ------------------------------------------------------------------------------------------ login

    @Transactional(noRollbackFor = ApiException.class) // keep LOGIN_FAILED audit rows
    public LoginResult login(String login, String password, String deviceId, String deviceLabel, ClientType client) {
        String loginKey = "login:" + (login == null ? "" : login.trim().toLowerCase());
        String ipKey = "ip:" + RequestMeta.current().map(RequestMeta::ip).orElse("unknown");
        long wait = rateLimiter.tryAttempt(loginKey, ipKey);
        if (wait > 0) {
            throw tooMany(wait);
        }

        Optional<AppUser> found = findByLogin(login);
        String hash = found.map(AppUser::getPasswordHash).orElse(dummyHash);
        boolean passwordOk = password != null && passwordEncoder.matches(password, hash);
        if (found.isEmpty() || !passwordOk) {
            audit.record("LOGIN_FAILED", "USER", found.map(AppUser::getId).orElse(null), null,
                    Map.of("reason", "bad credentials"));
            throw new ApiException(HttpStatus.UNAUTHORIZED, IdentityErrors.INVALID_CREDENTIALS,
                    "Mobile/email or password is wrong.");
        }
        AppUser user = found.get();
        if (!user.isActive()) {
            audit.record("LOGIN_FAILED", "USER", user.getId(), null, Map.of("reason", "inactive"));
            throw new ApiException(HttpStatus.FORBIDDEN, IdentityErrors.USER_INACTIVE,
                    "This user has been deactivated.");
        }
        rateLimiter.reset(loginKey);

        Optional<TrustedDevice> trusted = devices.findByUserIdAndDeviceId(user.getId(), deviceId)
                .filter(d -> !d.isRevoked());
        if (trusted.isPresent()) {
            trusted.get().seen(clock.instant());
            return new LoginResult(startSession(user, deviceId, client), null, null);
        }
        return new LoginResult(null, sendOtp(user, deviceId), maskEmail(user.getEmail()));
    }

    private UUID sendOtp(AppUser user, String deviceId) {
        String code = "%06d".formatted(RANDOM.nextInt(1_000_000));
        OtpChallenge challenge = otps.save(new OtpChallenge(user.getId(), deviceId, otpHash(user.getId(), code),
                clock.instant().plus(props.otpTtl())));
        otpSender.send(user.getEmail(), user.getName(), code);
        audit.record("OTP_SENT", "USER", user.getId());
        log.info("Login OTP sent to user {}", user.getId());
        return challenge.getId();
    }

    @Transactional(noRollbackFor = ApiException.class) // keep the attempt count and audit row
    public Session verifyOtp(UUID challengeId, String code, String deviceId, String deviceLabel, ClientType client) {
        OtpChallenge challenge = otps.findById(challengeId)
                .orElseThrow(() -> ApiException.badRequest(IdentityErrors.OTP_INVALID, "The code is wrong."));
        Instant now = clock.instant();
        if (!challenge.isUsable(now) || !java.util.Objects.equals(challenge.getDeviceId(), deviceId)) {
            throw ApiException.badRequest(IdentityErrors.OTP_EXPIRED, "This code has expired. Log in again.");
        }
        challenge.countAttempt();
        boolean ok = code != null && MessageDigest.isEqual(
                otpHash(challenge.getUserId(), code.trim()).getBytes(StandardCharsets.US_ASCII),
                challenge.getCodeHash().getBytes(StandardCharsets.US_ASCII));
        if (!ok) {
            audit.record("LOGIN_FAILED", "USER", challenge.getUserId(), null, Map.of("reason", "wrong OTP"));
            throw ApiException.badRequest(IdentityErrors.OTP_INVALID, "The code is wrong.");
        }
        challenge.consume(now);
        AppUser user = users.findById(challenge.getUserId()).filter(AppUser::isActive)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN, IdentityErrors.USER_INACTIVE,
                        "This user has been deactivated."));
        devices.findByUserIdAndDeviceId(user.getId(), deviceId).ifPresentOrElse(
                d -> d.reinstate(deviceLabel, now),
                () -> devices.save(new TrustedDevice(user.getId(), deviceId, deviceLabel, now)));
        return startSession(user, deviceId, client);
    }

    private Session startSession(AppUser user, String deviceId, ClientType client) {
        Instant now = clock.instant();
        user.recordLogin(now);
        audit.record("LOGIN", "USER", user.getId(), null, Map.of("client", client.name()));
        return issue(user, deviceId, client, now);
    }

    // ------------------------------------------------------------------------------------------ refresh / logout

    @Transactional(noRollbackFor = ApiException.class) // keep revocations when a stolen token is detected
    public Session refresh(String rawToken) {
        RefreshToken token = refreshTokens.findByHashForUpdate(sha256(rawToken))
                .orElseThrow(() -> unauthorized(IdentityErrors.REFRESH_TOKEN_INVALID, "Please log in again."));
        Instant now = clock.instant();
        if (token.isRevoked()) {
            // A rotated token was used again: treat as stolen and end every session of this user.
            refreshTokens.findLiveByUser(token.getUserId()).forEach(t -> t.revoke(now, null));
            audit.record("REFRESH_TOKEN_REUSED", "USER", token.getUserId());
            throw unauthorized(IdentityErrors.REFRESH_TOKEN_REUSED, "Please log in again.");
        }
        boolean idle = token.getClientType() == ClientType.WEB
                && token.getLastUsedAt().plus(props.webIdleTimeout()).isBefore(now);
        if (!now.isBefore(token.getExpiresAt()) || idle) {
            token.revoke(now, null);
            throw unauthorized(IdentityErrors.SESSION_EXPIRED, "Your session has ended. Please log in again.");
        }
        AppUser user = users.findById(token.getUserId()).filter(AppUser::isActive).orElse(null);
        if (user == null) {
            token.revoke(now, null);
            throw unauthorized(IdentityErrors.USER_INACTIVE, "This user has been deactivated.");
        }
        Session session = issue(user, token.getDeviceId(), token.getClientType(), now);
        token.revoke(now, null);
        return session;
    }

    @Transactional
    public void logout(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        refreshTokens.findByHashForUpdate(sha256(rawToken)).ifPresent(t -> {
            t.revoke(clock.instant(), null);
            audit.record("LOGOUT", "USER", t.getUserId());
        });
    }

    /** Ends every session of a user (deactivation). */
    @Transactional
    public void revokeAll(UUID userId) {
        Instant now = clock.instant();
        refreshTokens.findLiveByUser(userId).forEach(t -> t.revoke(now, null));
    }

    // ------------------------------------------------------------------------------------------ helpers

    MeView me(AppUser user) {
        List<PermissionService.Granted> granted = permissions.effective(user);
        return new MeView(user.getId(), user.getName(), user.getMobile(), user.getEmail(), user.getRole().name(),
                user.getReportsTo(), granted,
                Menu.visibleWith(granted.stream().map(PermissionService.Granted::code).toList()));
    }

    private Session issue(AppUser user, String deviceId, ClientType client, Instant now) {
        MeView me = me(user);
        Map<String, String> scopes = new LinkedHashMap<>();
        me.permissions().stream().filter(p -> p.scope() != DataScope.ALL)
                .forEach(p -> scopes.put(p.code(), p.scope().name()));
        AccessTokenIssuer.Issued access = tokenIssuer.issue(user.getId(), user.getName(), user.getRole().name(),
                me.permissions().stream().map(PermissionService.Granted::code).toList(), scopes);

        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        Instant refreshExpires = now.plus(client == ClientType.WEB ? props.webRefreshTtl() : props.mobileRefreshTtl());
        refreshTokens.save(new RefreshToken(user.getId(), sha256(refresh), deviceId, client, now, refreshExpires));
        return new Session(access.token(), access.expiresAt(), refresh, refreshExpires, client, me);
    }

    private Optional<AppUser> findByLogin(String login) {
        if (login == null || login.isBlank()) {
            return Optional.empty();
        }
        if (Mobiles.looksLikeEmail(login)) {
            return users.findByEmail(login.trim());
        }
        return Mobiles.normalize(login).flatMap(users::findByMobile);
    }

    private String otpHash(UUID userId, String code) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(otpKey);
            return HexFormat.of().formatHex(mac.doFinal((userId + "|" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    static String maskEmail(String email) {
        if (email == null) {
            return null;
        }
        int at = email.indexOf('@');
        if (at <= 1) {
            return "***" + email.substring(Math.max(at, 0));
        }
        return email.charAt(0) + "***" + email.substring(at);
    }

    private static ApiException tooMany(long waitSeconds) {
        return new ApiException(HttpStatus.TOO_MANY_REQUESTS, IdentityErrors.TOO_MANY_ATTEMPTS,
                "Too many login attempts. Try again in " + Math.max(1, (waitSeconds + 59) / 60) + " minutes.");
    }

    private static ApiException unauthorized(String code, String message) {
        return new ApiException(HttpStatus.UNAUTHORIZED, code, message);
    }
}
