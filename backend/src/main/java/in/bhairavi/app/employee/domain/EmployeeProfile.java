package in.bhairavi.app.employee.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import in.bhairavi.app.shared.audit.AuditedEntity;

/** Employee details beyond the login (EMP-01). Salary is a monthly amount in paise. */
@Entity
@Table(name = "employee_profile")
public class EmployeeProfile extends AuditedEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "photo_file_id")
    private UUID photoFileId;

    @Column(name = "joining_date")
    private LocalDate joiningDate;

    private Long salary;

    private String address;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected EmployeeProfile() {
    }

    public EmployeeProfile(UUID userId) {
        this.userId = userId;
    }

    public void update(LocalDate joiningDate, Long salary, String address) {
        this.joiningDate = joiningDate;
        this.salary = salary;
        this.address = address;
    }

    public void photo(UUID fileId) {
        this.photoFileId = fileId;
    }

    @Override
    public String auditEntityType() {
        return "EMPLOYEE";
    }

    @Override
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("userId", userId);
        s.put("photoFileId", photoFileId);
        s.put("joiningDate", joiningDate);
        s.put("salary", salary);
        s.put("address", address);
        s.put("deletedAt", deletedAt);
        return s;
    }

    public UUID getUserId() {
        return userId;
    }

    public UUID getPhotoFileId() {
        return photoFileId;
    }

    public LocalDate getJoiningDate() {
        return joiningDate;
    }

    public Long getSalary() {
        return salary;
    }

    public String getAddress() {
        return address;
    }
}
