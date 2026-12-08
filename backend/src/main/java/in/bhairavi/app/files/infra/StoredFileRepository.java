package in.bhairavi.app.files.infra;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import in.bhairavi.app.files.domain.StoredFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface StoredFileRepository extends JpaRepository<StoredFile, UUID> {

    @Query("select f from StoredFile f where f.id = :id and f.deletedAt is null")
    Optional<StoredFile> findActive(UUID id);

    /** Highest document version for an entity and document type, including soft-deleted versions. */
    @Query("""
            select coalesce(max(f.docVersion), 0) from StoredFile f
            where f.entityType = :entityType and f.entityId = :entityId and f.docType = :docType
            """)
    int maxDocVersion(String entityType, UUID entityId, String docType);

    @Query("""
            select f from StoredFile f
            where f.entityType = :entityType and f.entityId = :entityId and f.deletedAt is null
            order by f.docType, f.docVersion desc
            """)
    List<StoredFile> findForEntity(String entityType, UUID entityId);
}
