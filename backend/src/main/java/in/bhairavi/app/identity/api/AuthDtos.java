package in.bhairavi.app.identity.api;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import in.bhairavi.app.identity.application.MeView;
import in.bhairavi.app.identity.domain.ClientType;

final class AuthDtos {

    private AuthDtos() {
    }

    static final String DEVICE_ID = "[A-Za-z0-9._:-]{8,100}";

    record LoginRequest(
            @NotBlank @Size(max = 254) String login,
            @NotBlank @Size(max = 200) String password,
            @NotBlank @Pattern(regexp = DEVICE_ID) String deviceId,
            @Size(max = 200) String deviceLabel,
            @NotNull ClientType clientType) {
    }

    record OtpVerifyRequest(
            @NotNull UUID challengeId,
            @NotBlank @Pattern(regexp = "\\d{6}") String code,
            @NotBlank @Pattern(regexp = DEVICE_ID) String deviceId,
            @Size(max = 200) String deviceLabel,
            @NotNull ClientType clientType) {
    }

    /** Mobile apps send the refresh token in the body; the web app sends nothing and the cookie is used. */
    record RefreshRequest(String refreshToken) {
    }

    enum LoginStatus { OK, OTP_REQUIRED }

    /** {@code refreshToken} is null for WEB clients: it is set as an httpOnly cookie instead. */
    record LoginResponse(LoginStatus status, UUID otpChallengeId, String otpSentTo, String accessToken,
            Instant accessTokenExpiresAt, String refreshToken, Instant refreshTokenExpiresAt, MeView user) {
    }
}
