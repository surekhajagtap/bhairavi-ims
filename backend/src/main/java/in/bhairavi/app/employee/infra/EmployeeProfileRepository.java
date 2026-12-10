package in.bhairavi.app.employee.infra;

import java.util.Optional;
import java.util.UUID;

import in.bhairavi.app.employee.domain.EmployeeProfile;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EmployeeProfileRepository extends JpaRepository<EmployeeProfile, UUID> {

    Optional<EmployeeProfile> findByUserId(UUID userId);
}
