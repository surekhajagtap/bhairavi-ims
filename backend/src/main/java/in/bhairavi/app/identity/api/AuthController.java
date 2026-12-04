package in.bhairavi.app.identity.api;

import java.time.Duration;
import java.time.Instant;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import in.bhairavi.app.identity.api.AuthDtos.LoginRequest;
import in.bhairavi.app.identity.api.AuthDtos.LoginResponse;
import in.bhairavi.app.identity.api.AuthDtos.LoginStatus;
import in.bhairavi.app.identity.api.AuthDtos.OtpVerifyRequest;
import in.bhairavi.app.identity.api.AuthDtos.RefreshRequest;
import in.bhairavi.app.identity.application.AuthService;
import in.bhairavi.app.identity.application.AuthService.Session;
import in.bhairavi.app.identity.application.IdentityErrors;
import in.bhairavi.app.identity.domain.ClientType;
import in.bhairavi.app.identity.infra.IdentityProperties;
import in.bhairavi.app.shared.error.ApiException;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Public login endpoints (no permission code: the caller is not logged in yet). */
@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Auth")
class AuthController {

    static final String REFRESH_COOKIE = "bh_rt";
    static final String COOKIE_PATH = "/api/v1/auth";

    private final AuthService auth;
    private final IdentityProperties props;

    AuthController(AuthService auth, IdentityProperties props) {
        this.auth = auth;
        this.props = props;
    }

    @Operation(summary = "Log in with mobile or email + password. New devices get an email OTP first.")
    @PostMapping("/login")
    @PreAuthorize("permitAll()")
    LoginResponse login(@Valid @RequestBody LoginRequest req, HttpServletResponse res) {
        AuthService.LoginResult result = auth.login(req.login(), req.password(), req.deviceId(), req.deviceLabel(),
                req.clientType());
        if (result.otpRequired()) {
            return new LoginResponse(LoginStatus.OTP_REQUIRED, result.otpChallengeId(), result.otpSentTo(),
                    null, null, null, null, null);
        }
        return session(result.session(), res);
    }

    @Operation(summary = "Complete login with the 6-digit code sent by email; the device becomes trusted.")
    @PostMapping("/otp/verify")
    @PreAuthorize("permitAll()")
    LoginResponse verifyOtp(@Valid @RequestBody OtpVerifyRequest req, HttpServletResponse res) {
        return session(auth.verifyOtp(req.challengeId(), req.code(), req.deviceId(), req.deviceLabel(),
                req.clientType()), res);
    }

    @Operation(summary = "Exchange a refresh token (body or cookie) for new tokens. The old one stops working.")
    @PostMapping("/refresh")
    @PreAuthorize("permitAll()")
    LoginResponse refresh(@RequestBody(required = false) RefreshRequest req,
            @CookieValue(name = REFRESH_COOKIE, required = false) String cookie, HttpServletResponse res) {
        String token = req != null && req.refreshToken() != null ? req.refreshToken() : cookie;
        if (token == null || token.isBlank()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, IdentityErrors.REFRESH_TOKEN_INVALID,
                    "Please log in again.");
        }
        try {
            return session(auth.refresh(token), res);
        } catch (ApiException e) {
            clearCookie(res);
            throw e;
        }
    }

    @Operation(summary = "End this session (revokes the refresh token)")
    @PostMapping("/logout")
    @PreAuthorize("permitAll()")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void logout(@RequestBody(required = false) RefreshRequest req,
            @CookieValue(name = REFRESH_COOKIE, required = false) String cookie, HttpServletResponse res) {
        auth.logout(req != null && req.refreshToken() != null ? req.refreshToken() : cookie);
        clearCookie(res);
    }

    private LoginResponse session(Session s, HttpServletResponse res) {
        String bodyToken = s.refreshToken();
        if (s.clientType() == ClientType.WEB) {
            setCookie(res, s.refreshToken(), s.refreshTokenExpiresAt());
            bodyToken = null;
        }
        return new LoginResponse(LoginStatus.OK, null, null, s.accessToken(), s.accessTokenExpiresAt(), bodyToken,
                s.refreshTokenExpiresAt(), s.user());
    }

    private void setCookie(HttpServletResponse res, String value, Instant expiresAt) {
        res.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(REFRESH_COOKIE, value)
                .httpOnly(true).secure(props.secureCookies()).sameSite("Strict").path(COOKIE_PATH)
                .maxAge(Duration.between(Instant.now(), expiresAt)).build().toString());
    }

    private void clearCookie(HttpServletResponse res) {
        res.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(REFRESH_COOKIE, "")
                .httpOnly(true).secure(props.secureCookies()).sameSite("Strict").path(COOKIE_PATH)
                .maxAge(0).build().toString());
    }
}
