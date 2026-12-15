package in.bhairavi.app.shared.pdf;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Gotenberg (Chromium HTML → PDF) address; in Docker Compose "http://gotenberg:3000". */
@ConfigurationProperties("bhairavi.pdf")
public record PdfProperties(String gotenbergUrl, Duration timeout) {

    public PdfProperties {
        gotenbergUrl = gotenbergUrl == null || gotenbergUrl.isBlank() ? "http://localhost:3000" : gotenbergUrl;
        timeout = timeout == null ? Duration.ofSeconds(30) : timeout;
    }
}
