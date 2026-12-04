package in.bhairavi.app.shared.context;

import java.util.Optional;

/**
 * Who/where a request came from, for the audit log (AUD-01: IP/device). Set per request by {@link RequestMetaFilter}.
 */
public record RequestMeta(String requestId, String ip, String device) {

    private static final ThreadLocal<RequestMeta> CURRENT = new ThreadLocal<>();

    public static Optional<RequestMeta> current() {
        return Optional.ofNullable(CURRENT.get());
    }

    static void set(RequestMeta meta) {
        CURRENT.set(meta);
    }

    static void clear() {
        CURRENT.remove();
    }
}
