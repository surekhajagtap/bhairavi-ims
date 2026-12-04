package in.bhairavi.app.identity.infra;

import java.util.List;
import java.util.UUID;

import in.bhairavi.app.identity.domain.UserPermission;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserPermissionRepository extends JpaRepository<UserPermission, UUID> {

    List<UserPermission> findByUserId(UUID userId);
}
