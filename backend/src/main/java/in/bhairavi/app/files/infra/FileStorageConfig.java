package in.bhairavi.app.files.infra;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.SecureRandom;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration(proxyBeanMethods = false)
class FileStorageConfig {

    private static final Logger log = LoggerFactory.getLogger(FileStorageConfig.class);

    @Bean
    @ConditionalOnProperty(name = "bhairavi.files.storage", havingValue = "S3")
    FileStorage s3FileStorage(FilesProperties props) {
        if (props.s3Bucket() == null || props.s3Bucket().isBlank()) {
            throw new IllegalStateException("bhairavi.files.s3-bucket must be set when storage is S3");
        }
        Region region = Region.of(props.s3Region() == null ? "ap-south-1" : props.s3Region());
        return new S3FileStorage(S3Client.builder().region(region).build(),
                S3Presigner.builder().region(region).build(), props.s3Bucket());
    }

    @Bean
    @ConditionalOnProperty(name = "bhairavi.files.storage", havingValue = "LOCAL", matchIfMissing = true)
    LocalFileStorage localFileStorage(FilesProperties props) {
        byte[] key;
        if (props.localSigningKey() == null || props.localSigningKey().isBlank()) {
            key = new byte[32];
            new SecureRandom().nextBytes(key);
            log.info("Local file storage: no signing key set, using a random key (links reset on restart)");
        } else {
            key = props.localSigningKey().getBytes(StandardCharsets.UTF_8);
        }
        log.info("Local file storage at {}", Path.of(props.localDir()).toAbsolutePath());
        return new LocalFileStorage(Path.of(props.localDir()), key);
    }
}
