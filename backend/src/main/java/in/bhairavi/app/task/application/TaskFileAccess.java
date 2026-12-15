package in.bhairavi.app.task.application;

import java.util.UUID;

import in.bhairavi.app.files.FileAccessPolicy;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.security.AuthUser;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/** Photos and files of a to-do can be opened by the people who may see the to-do. */
@Component
class TaskFileAccess implements FileAccessPolicy {

    private final ObjectProvider<TaskService> tasks;

    TaskFileAccess(ObjectProvider<TaskService> tasks) {
        this.tasks = tasks;
    }

    @Override
    public String entityType() {
        return TaskService.ENTITY_TYPE;
    }

    @Override
    public boolean canView(AuthUser user, UUID entityId) {
        try {
            tasks.getObject().get(user, entityId);
            return true;
        } catch (ApiException | org.springframework.security.access.AccessDeniedException e) {
            return false;
        }
    }
}
