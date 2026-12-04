package in.bhairavi.app.files.infra;

import java.nio.charset.StandardCharsets;

final class ContentDisposition {

    private ContentDisposition() {
    }

    static String inline(String fileName) {
        return org.springframework.http.ContentDisposition.inline()
                .filename(fileName, StandardCharsets.UTF_8).build().toString();
    }
}
