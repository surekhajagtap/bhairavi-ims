package in.bhairavi.app.settings.infra;

import java.util.Optional;
import java.util.UUID;

import in.bhairavi.app.settings.domain.FirmSettings;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FirmSettingsRepository extends JpaRepository<FirmSettings, UUID> {

    @Query("select s from FirmSettings s")
    Optional<FirmSettings> findSingleton();
}
