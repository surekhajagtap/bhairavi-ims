package in.bhairavi.app.files;

import java.time.Instant;

/** A short-lived download link (5 minutes by default). */
public record FileLink(String url, Instant expiresAt) {
}
