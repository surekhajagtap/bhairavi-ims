package in.bhairavi.app.files.infra;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Dev-only storage in a local folder. Download links point to the API and carry an HMAC signature and expiry,
 * so they behave like S3 presigned URLs.
 */
public class LocalFileStorage implements FileStorage {

    public static final String DOWNLOAD_PATH = "/api/v1/files/local/";

    private final Path root;
    private final byte[] signingKey;

    LocalFileStorage(Path root, byte[] signingKey) {
        this.root = root.toAbsolutePath().normalize();
        this.signingKey = signingKey;
    }

    @Override
    public void put(String key, byte[] content, String mime) {
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content, StandardOpenOption.CREATE_NEW);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not store file " + key, e);
        }
    }

    @Override
    public byte[] get(String key) {
        return read(key);
    }

    @Override
    public String downloadUrl(UUID fileId, String key, String fileName, String mime, Instant expiresAt) {
        long expires = expiresAt.getEpochSecond();
        return DOWNLOAD_PATH + fileId + "?expires=" + expires + "&sig=" + sign(fileId, expires);
    }

    public boolean verify(UUID fileId, long expires, String signature, Instant now) {
        if (signature == null || now.getEpochSecond() > expires) {
            return false;
        }
        return MessageDigest.isEqual(sign(fileId, expires).getBytes(StandardCharsets.US_ASCII),
                signature.getBytes(StandardCharsets.US_ASCII));
    }

    public byte[] read(String key) {
        try {
            return Files.readAllBytes(resolve(key));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read file " + key, e);
        }
    }

    private Path resolve(String key) {
        Path p = root.resolve(key).normalize();
        if (!p.startsWith(root)) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        return p;
    }

    private String sign(UUID fileId, long expires) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(signingKey, "HmacSHA256"));
            byte[] sig = mac.doFinal((fileId + "|" + expires).getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(sig);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
