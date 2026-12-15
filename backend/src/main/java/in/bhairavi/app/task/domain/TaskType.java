package in.bhairavi.app.task.domain;

import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import in.bhairavi.app.shared.audit.AuditedEntity;

/** A kind of to-do with its default TAT (TASK-05); seeded with the owner's list, editable by the Super Admin. */
@Entity
@Table(name = "task_type")
public class TaskType extends AuditedEntity {

    @Column(nullable = false)
    private String name;

    @Column(name = "default_tat_min", nullable = false)
    private int defaultTatMin;

    @Column(name = "auto_source")
    private String autoSource;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    protected TaskType() {
    }

    public TaskType(String name, int defaultTatMin, int sortOrder) {
        this.name = name;
        this.defaultTatMin = defaultTatMin;
        this.sortOrder = sortOrder;
    }

    public void change(String name, int defaultTatMin, boolean active) {
        this.name = name;
        this.defaultTatMin = defaultTatMin;
        this.active = active;
    }

    @Override
    public String auditEntityType() {
        return "TASK_TYPE";
    }

    @Override
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("name", name);
        s.put("defaultTatMin", defaultTatMin);
        s.put("active", active);
        return s;
    }

    public String getName() {
        return name;
    }

    public int getDefaultTatMin() {
        return defaultTatMin;
    }

    public String getAutoSource() {
        return autoSource;
    }

    public boolean isActive() {
        return active;
    }

    public int getSortOrder() {
        return sortOrder;
    }
}
