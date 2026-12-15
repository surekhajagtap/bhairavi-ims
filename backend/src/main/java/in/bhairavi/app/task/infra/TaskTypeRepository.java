package in.bhairavi.app.task.infra;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import in.bhairavi.app.task.domain.TaskType;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TaskTypeRepository extends JpaRepository<TaskType, UUID> {

    List<TaskType> findAllByOrderBySortOrderAscNameAsc();

    Optional<TaskType> findFirstByAutoSourceAndActiveTrue(String autoSource);
}
