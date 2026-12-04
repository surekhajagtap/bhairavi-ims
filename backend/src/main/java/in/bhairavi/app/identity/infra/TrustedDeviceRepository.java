package in.bhairavi.app.identity.infra;

import java.util.Optional;
import java.util.UUID;

import in.bhairavi.app.identity.domain.TrustedDevice;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrustedDeviceRepository extends JpaRepository<TrustedDevice, UUID> {

    Optional<TrustedDevice> findByUserIdAndDeviceId(UUID userId, String deviceId);
}
