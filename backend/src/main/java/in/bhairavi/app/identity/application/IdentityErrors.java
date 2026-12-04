package in.bhairavi.app.identity.application;

/** Error codes of the identity module. */
public final class IdentityErrors {

    public static final String INVALID_CREDENTIALS = "INVALID_CREDENTIALS";
    public static final String USER_INACTIVE = "USER_INACTIVE";
    public static final String TOO_MANY_ATTEMPTS = "TOO_MANY_ATTEMPTS";
    public static final String OTP_INVALID = "OTP_INVALID";
    public static final String OTP_EXPIRED = "OTP_EXPIRED";
    public static final String REFRESH_TOKEN_INVALID = "REFRESH_TOKEN_INVALID";
    public static final String REFRESH_TOKEN_REUSED = "REFRESH_TOKEN_REUSED";
    public static final String SESSION_EXPIRED = "SESSION_EXPIRED";
    public static final String USER_NOT_FOUND = "USER_NOT_FOUND";
    public static final String MOBILE_TAKEN = "MOBILE_TAKEN";
    public static final String EMAIL_TAKEN = "EMAIL_TAKEN";
    public static final String MOBILE_INVALID = "MOBILE_INVALID";
    public static final String ROLE_NOT_ALLOWED = "ROLE_NOT_ALLOWED";
    public static final String REPORTS_TO_INVALID = "REPORTS_TO_INVALID";
    public static final String PERMISSION_NOT_ALLOWED = "PERMISSION_NOT_ALLOWED";
    public static final String CANNOT_CHANGE_SELF = "CANNOT_CHANGE_SELF";

    private IdentityErrors() {
    }
}
