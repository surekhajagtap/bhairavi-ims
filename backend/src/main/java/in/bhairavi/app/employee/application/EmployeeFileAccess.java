package in.bhairavi.app.employee.application;

import java.util.UUID;

import in.bhairavi.app.files.FileAccessPolicy;
import in.bhairavi.app.shared.security.AuthUser;
import org.springframework.stereotype.Component;

/** Employee documents: people who may see employees, and the employee themself. */
@Component
class EmployeeFileAccess implements FileAccessPolicy {

    @Override
    public String entityType() {
        return EmployeeService.ENTITY_TYPE;
    }

    @Override
    public boolean canView(AuthUser user, UUID entityId) {
        return user.has("EMPLOYEE:VIEW") || user.userId().equals(entityId);
    }
}
