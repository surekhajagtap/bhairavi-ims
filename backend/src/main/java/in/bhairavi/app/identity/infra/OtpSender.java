package in.bhairavi.app.identity.infra;

/** Delivers a login OTP to a staff user. Email in R1 (AUTH-01). Never to investors. */
public interface OtpSender {

    void send(String email, String name, String code);
}
