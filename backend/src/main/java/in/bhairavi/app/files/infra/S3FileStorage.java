package in.bhairavi.app.files.infra;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/** Private S3 bucket with presigned GET links (TRD section 2). Credentials from the default AWS chain. */
class S3FileStorage implements FileStorage {

    private final S3Client s3;
    private final S3Presigner presigner;
    private final String bucket;

    S3FileStorage(S3Client s3, S3Presigner presigner, String bucket) {
        this.s3 = s3;
        this.presigner = presigner;
        this.bucket = bucket;
    }

    @Override
    public void put(String key, byte[] content, String mime) {
        s3.putObject(PutObjectRequest.builder()
                .bucket(bucket)
                .key(key)
                .contentType(mime)
                .serverSideEncryption(ServerSideEncryption.AES256)
                .build(), RequestBody.fromBytes(content));
    }

    @Override
    public byte[] get(String key) {
        return s3.getObjectAsBytes(g -> g.bucket(bucket).key(key)).asByteArray();
    }

    @Override
    public String downloadUrl(UUID fileId, String key, String fileName, String mime, Instant expiresAt) {
        Duration ttl = Duration.between(Instant.now(), expiresAt);
        return presigner.presignGetObject(r -> r
                .signatureDuration(ttl.isNegative() ? Duration.ofSeconds(1) : ttl)
                .getObjectRequest(g -> g.bucket(bucket).key(key)
                        .responseContentType(mime)
                        .responseContentDisposition(ContentDisposition.inline(fileName))))
                .url().toString();
    }
}
