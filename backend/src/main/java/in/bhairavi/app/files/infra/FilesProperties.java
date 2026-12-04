package in.bhairavi.app.files.infra;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;

@ConfigurationProperties("bhairavi.files")
public record FilesProperties(
        Storage storage,
        DataSize maxSize,
        Duration linkTtl,
        String localDir,
        String localSigningKey,
        String s3Bucket,
        String s3Region) {

    public enum Storage { LOCAL, S3 }

    public FilesProperties {
        storage = storage == null ? Storage.LOCAL : storage;
        maxSize = maxSize == null ? DataSize.ofMegabytes(5) : maxSize;
        linkTtl = linkTtl == null ? Duration.ofMinutes(5) : linkTtl;
        localDir = localDir == null || localDir.isBlank() ? "./data/files" : localDir;
    }
}
