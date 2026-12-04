package in.bhairavi.app.shared.context;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Captures request id, client IP and device for logs and the audit trail.
 * The client IP comes from the servlet container; behind Caddy, forwarded headers are applied by
 * {@code server.forward-headers-strategy} so spoofed headers from outside are not trusted.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
class RequestMetaFilter extends OncePerRequestFilter {

    static final String REQUEST_ID_HEADER = "X-Request-Id";
    static final String DEVICE_HEADER = "X-Device-Id";
    private static final Pattern SAFE = Pattern.compile("[A-Za-z0-9._:-]{1,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String requestId = sanitize(request.getHeader(REQUEST_ID_HEADER));
        if (requestId == null) {
            requestId = UUID.randomUUID().toString();
        }
        String device = sanitizeDevice(request.getHeader(DEVICE_HEADER), request.getHeader("User-Agent"));
        RequestMeta.set(new RequestMeta(requestId, request.getRemoteAddr(), device));
        MDC.put("requestId", requestId);
        response.setHeader(REQUEST_ID_HEADER, requestId);
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove("requestId");
            RequestMeta.clear();
        }
    }

    private static String sanitize(String value) {
        return value != null && SAFE.matcher(value).matches() ? value : null;
    }

    private static String sanitizeDevice(String deviceId, String userAgent) {
        String id = sanitize(deviceId);
        String ua = userAgent == null ? "" : userAgent.replaceAll("[\\r\\n]", " ");
        String combined = (id == null ? "" : id + " | ") + ua;
        return combined.length() > 200 ? combined.substring(0, 200) : combined;
    }
}
