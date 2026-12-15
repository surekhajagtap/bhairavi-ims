package in.bhairavi.app.task.infra;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import in.bhairavi.app.task.domain.ChecklistItem;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChecklistRepository extends JpaRepository<ChecklistItem, UUID> {

    List<ChecklistItem> findByTaskIdOrderByPosition(UUID taskId);

    List<ChecklistItem> findByTaskIdInOrderByPosition(Collection<UUID> taskIds);
}
