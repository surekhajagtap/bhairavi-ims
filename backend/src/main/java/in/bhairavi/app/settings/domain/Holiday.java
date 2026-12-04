package in.bhairavi.app.settings.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import in.bhairavi.app.shared.audit.AuditedEntity;

/** A firm holiday (LV-03). Excluded from absence and TAT. Soft-deleted. */
@Entity
@Table(name = "holiday")
public class Holiday extends AuditedEntity {

    @Column(name = "holiday_date", nullable = false, updatable = false)
    private LocalDate date;

    @Column(nullable = false)
    private String name;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Holiday() {
    }

    public Holiday(LocalDate date, String name) {
        this.date = date;
        this.name = name;
    }

    public void delete(Instant at) {
        this.deletedAt = at;
    }

    @Override
    public String auditEntityType() {
        return "HOLIDAY";
    }

    @Override
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("date", date);
        s.put("name", name);
        s.put("deletedAt", deletedAt);
        return s;
    }

    public LocalDate getDate() {
        return date;
    }

    public String getName() {
        return name;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}
