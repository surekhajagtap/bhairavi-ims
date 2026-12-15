package in.bhairavi.app.shared.pdf;

import java.nio.charset.StandardCharsets;

import in.bhairavi.app.shared.error.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * HTML → A4 PDF through Gotenberg's Chromium (TRD 6.7). The HTML must be self-contained (images as data URIs); fonts
 * come from the Gotenberg image, which includes Noto Sans Devanagari for correct Marathi conjuncts.
 */
@Component
public class PdfRenderer {

    public static final String PDF_UNAVAILABLE = "PDF_UNAVAILABLE";
    private static final Logger log = LoggerFactory.getLogger(PdfRenderer.class);

    private final RestClient client;

    PdfRenderer(PdfProperties props) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) props.timeout().toMillis());
        factory.setReadTimeout((int) props.timeout().toMillis());
        this.client = RestClient.builder().baseUrl(props.gotenbergUrl()).requestFactory(factory).build();
    }

    public byte[] a4(String html) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("files", new ByteArrayResource(html.getBytes(StandardCharsets.UTF_8)) {
            @Override
            public String getFilename() {
                return "index.html";
            }
        });
        form.add("paperWidth", "8.27");
        form.add("paperHeight", "11.7");
        form.add("marginTop", "0.4");
        form.add("marginBottom", "0.4");
        form.add("marginLeft", "0.5");
        form.add("marginRight", "0.5");
        form.add("printBackground", "true");
        try {
            byte[] pdf = client.post().uri("/forms/chromium/convert/html").contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(form).retrieve().body(byte[].class);
            if (pdf == null || pdf.length < 5) {
                throw new RestClientException("empty PDF");
            }
            return pdf;
        } catch (RestClientException e) {
            log.warn("PDF service failed: {}", e.getMessage());
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, PDF_UNAVAILABLE,
                    "The note could not be made right now. Please try again in a minute.");
        }
    }
}
