package in.bhairavi.app.files.domain;

import java.util.Arrays;
import java.util.Optional;

/**
 * Allowed upload types (INVR-03: PDF/JPG/PNG). Detected from the file's first bytes, not from the client's
 * Content-Type or file name.
 */
public enum FileType {
    PDF("application/pdf", new byte[] {'%', 'P', 'D', 'F', '-'}),
    JPEG("image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}),
    PNG("image/png", new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});

    private final String mime;
    private final byte[] magic;

    FileType(String mime, byte[] magic) {
        this.mime = mime;
        this.magic = magic;
    }

    public String mime() {
        return mime;
    }

    public static Optional<FileType> detect(byte[] head) {
        return Arrays.stream(values()).filter(t -> startsWith(head, t.magic)).findFirst();
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }
}
