package in.bhairavi.app.files.application;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import in.bhairavi.app.files.FileAccessPolicy;
import in.bhairavi.app.files.FileInfo;
import in.bhairavi.app.files.FileLink;
import in.bhairavi.app.files.FilesFacade;
import in.bhairavi.app.files.domain.FileType;
import in.bhairavi.app.files.domain.StoredFile;
import in.bhairavi.app.files.infra.FileStorage;
import in.bhairavi.app.files.infra.FilesProperties;
import in.bhairavi.app.files.infra.StoredFileRepository;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.id.UuidV7;
import in.bhairavi.app.shared.security.CurrentUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FileService implements FilesFacade {

    public static final String FILE_NOT_FOUND = "FILE_NOT_FOUND";
    public static final String FILE_EMPTY = "FILE_EMPTY";
    public static final String FILE_TOO_LARGE = "FILE_TOO_LARGE";
    public static final String FILE_TYPE_NOT_ALLOWED = "FILE_TYPE_NOT_ALLOWED";
    public static final String FILE_LINK_INCOMPLETE = "FILE_LINK_INCOMPLETE";

    private static final Logger log = LoggerFactory.getLogger(FileService.class);
    private static final Pattern CODE = Pattern.compile("[A-Z][A-Z0-9_]{0,59}");
    private static final DateTimeFormatter KEY_PREFIX = DateTimeFormatter.ofPattern("yyyy/MM").withZone(ZoneOffset.UTC);

    private final StoredFileRepository repository;
    private final FileStorage storage;
    private final FilesProperties props;
    private final Clock clock;
    /** Looked up on first use: policies (e.g. investor) depend on this service themselves. */
    private final ObjectProvider<FileAccessPolicy> policyBeans;
    private volatile Map<String, FileAccessPolicy> policies;

    FileService(StoredFileRepository repository, FileStorage storage, FilesProperties props, Clock clock,
            ObjectProvider<FileAccessPolicy> policyBeans) {
        this.policyBeans = policyBeans;
        this.repository = repository;
        this.storage = storage;
        this.props = props;
        this.clock = clock;
    }

    /**
     * Stores an upload. When entity type, entity id and document type are all given, the file becomes the next
     * version of that document (INVR-03 keep versions).
     */
    @Transactional
    public FileInfo upload(MultipartFile file, String entityType, UUID entityId, String docType) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest(FILE_EMPTY, "The file is empty.");
        }
        if (file.getSize() > props.maxSize().toBytes()) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE, FILE_TOO_LARGE,
                    "Files can be at most " + props.maxSize().toMegabytes() + " MB.");
        }
        boolean linked = entityType != null || entityId != null || docType != null;
        if (linked && (entityType == null || entityId == null || docType == null)) {
            throw ApiException.badRequest(FILE_LINK_INCOMPLETE,
                    "Give entity type, entity id and document type together, or none of them.");
        }
        if (linked && (!CODE.matcher(entityType).matches() || !CODE.matcher(docType).matches())) {
            throw ApiException.badRequest(FILE_LINK_INCOMPLETE,
                    "Entity type and document type must be upper-case codes, e.g. INVESTOR and PAN_CARD.");
        }
        return store(bytes(file), file.getOriginalFilename(), entityType, entityId, docType, linked);
    }

    @Override
    @Transactional
    public FileInfo storeFor(byte[] content, String fileName, String entityType, UUID entityId, String docType) {
        if (content == null || content.length == 0) {
            throw ApiException.badRequest(FILE_EMPTY, "The file is empty.");
        }
        if (content.length > props.maxSize().toBytes()) {
            throw new ApiException(HttpStatus.CONTENT_TOO_LARGE, FILE_TOO_LARGE,
                    "Files can be at most " + props.maxSize().toMegabytes() + " MB.");
        }
        return store(content, fileName, entityType, entityId, docType, true);
    }

    private FileInfo store(byte[] content, String originalName, String entityType, UUID entityId, String docType,
            boolean linked) {
        FileType type = FileType.detect(Arrays.copyOf(content, Math.min(content.length, 16)))
                .orElseThrow(() -> ApiException.badRequest(FILE_TYPE_NOT_ALLOWED, "Only PDF, JPG and PNG files are allowed."));

        int docVersion = linked ? repository.maxDocVersion(entityType, entityId, docType) + 1 : 1;
        String key = "files/" + KEY_PREFIX.format(clock.instant()) + "/" + UuidV7.next();
        StoredFile stored = new StoredFile(key, cleanName(originalName), type.mime(), content.length,
                entityType, entityId, docType, docVersion, sha256(content));
        repository.saveAndFlush(stored); // DB first: a unique-index clash fails before bytes are written
        storage.put(key, content, type.mime());
        log.info("Stored file {} ({} bytes, {})", stored.getId(), content.length, type.mime());
        return toInfo(stored);
    }

    @Override
    @Transactional
    public FileInfo uploadFor(MultipartFile file, String entityType, UUID entityId, String docType) {
        return upload(file, entityType, entityId, docType);
    }

    @Override
    @Transactional
    public void deleteFor(String entityType, UUID entityId, UUID fileId) {
        StoredFile f = repository.findActive(fileId)
                .filter(x -> entityType.equals(x.getEntityType()) && entityId.equals(x.getEntityId()))
                .orElseThrow(() -> ApiException.notFound(FILE_NOT_FOUND, "File not found."));
        f.markDeleted(clock.instant());
        log.info("Soft-deleted file {} of {} {}", f.getId(), entityType, entityId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FileInfo> listFor(String entityType, UUID entityId) {
        return repository.findForEntity(entityType, entityId).stream().map(FileService::toInfo).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<FileInfo> find(UUID fileId) {
        return repository.findActive(fileId).map(FileService::toInfo);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<byte[]> content(UUID fileId) {
        return repository.findActive(fileId).map(f -> storage.get(f.getStorageKey()));
    }

    @Override
    @Transactional(readOnly = true)
    public FileLink downloadLink(UUID fileId) {
        StoredFile f = repository.findActive(fileId)
                .filter(this::callerMayOpen)
                .orElseThrow(() -> ApiException.notFound(FILE_NOT_FOUND, "File not found."));
        Instant expiresAt = clock.instant().plus(props.linkTtl());
        return new FileLink(storage.downloadUrl(f.getId(), f.getStorageKey(), f.getFileName(), f.getMime(), expiresAt),
                expiresAt);
    }

    /** Out-of-scope files look "not found", like the records they belong to. System calls (no user) may open all. */
    private boolean callerMayOpen(StoredFile f) {
        if (policies == null) {
            policies = policyBeans.orderedStream().collect(Collectors.toMap(FileAccessPolicy::entityType, p -> p));
        }
        FileAccessPolicy policy = f.getEntityType() == null ? null : policies.get(f.getEntityType());
        if (policy == null) {
            return true;
        }
        return CurrentUser.get().map(u -> policy.canView(u, f.getEntityId())).orElse(true);
    }

    private static byte[] bytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String cleanName(String original) {
        String name = original == null || original.isBlank() ? "file" : original;
        name = name.replaceAll("^.*[\\\\/]", "").replaceAll("[\\p{Cntrl}\"]", "_");
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    private static FileInfo toInfo(StoredFile f) {
        return new FileInfo(f.getId(), f.getFileName(), f.getMime(), f.getSize(), f.getEntityType(), f.getEntityId(),
                f.getDocType(), f.getDocVersion(), f.getCreatedAt(), f.getSha256());
    }

    private static String sha256(byte[] content) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(content));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
