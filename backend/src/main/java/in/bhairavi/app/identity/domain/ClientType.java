package in.bhairavi.app.identity.domain;

/** WEB: refresh token in an httpOnly cookie, 30 days, 30-minute idle timeout (AUTH-04). MOBILE: 90 days. */
public enum ClientType {
    WEB, MOBILE
}
