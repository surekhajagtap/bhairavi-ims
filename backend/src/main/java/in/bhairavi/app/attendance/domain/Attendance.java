package in.bhairavi.app.attendance.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import in.bhairavi.app.shared.audit.AuditedEntity;

/** One person's attendance on one IST date. The activity log keeps times, status and distance, not coordinates. */
@Entity
@Table(name = "attendance")
public class Attendance extends AuditedEntity {

    /** A GPS reading from the phone. */
    public record Fix(BigDecimal lat, BigDecimal lng, Double accuracyM, boolean mocked) {
    }

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "work_date", nullable = false, updatable = false)
    private LocalDate workDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AttendanceStatus status;

    @Column(name = "in_at")
    private Instant inAt;

    @Column(name = "in_lat")
    private BigDecimal inLat;

    @Column(name = "in_lng")
    private BigDecimal inLng;

    @Column(name = "in_accuracy")
    private BigDecimal inAccuracy;

    @Column(name = "in_mocked", nullable = false)
    private boolean inMocked;

    @Column(name = "in_distance_m")
    private Integer inDistanceM;

    @Column(name = "minutes_late", nullable = false)
    private int minutesLate;

    @Column(name = "late_reason")
    private String lateReason;

    @Column(name = "task_id")
    private UUID taskId;

    @Column(name = "out_at")
    private Instant outAt;

    @Column(name = "out_lat")
    private BigDecimal outLat;

    @Column(name = "out_lng")
    private BigDecimal outLng;

    @Column(name = "out_accuracy")
    private BigDecimal outAccuracy;

    @Column(name = "out_mocked", nullable = false)
    private boolean outMocked;

    @Column(name = "out_distance_m")
    private Integer outDistanceM;

    @Column(name = "worked_min")
    private Integer workedMin;

    @Column(nullable = false)
    private boolean flagged;

    @Column(name = "flag_reason")
    private String flagReason;

    protected Attendance() {
    }

    public static Attendance checkIn(UUID userId, LocalDate day, Instant at, Fix fix, int distanceM,
            AttendanceStatus status, int minutesLate, String lateReason, UUID taskId, String flag) {
        Attendance a = new Attendance();
        a.userId = userId;
        a.workDate = day;
        a.status = status;
        a.inAt = at;
        a.inLat = fix.lat();
        a.inLng = fix.lng();
        a.inAccuracy = fix.accuracyM() == null ? null : BigDecimal.valueOf(fix.accuracyM());
        a.inMocked = fix.mocked();
        a.inDistanceM = distanceM;
        a.minutesLate = minutesLate;
        a.lateReason = lateReason;
        a.taskId = taskId;
        a.addFlag(flag);
        return a;
    }

    /** No check-in on a working day (marked the night after, ATT-07). */
    public static Attendance absent(UUID userId, LocalDate day) {
        Attendance a = new Attendance();
        a.userId = userId;
        a.workDate = day;
        a.status = AttendanceStatus.ABSENT;
        return a;
    }

    public void checkOut(Instant at, Fix fix, int distanceM, String flag) {
        this.outAt = at;
        this.outLat = fix.lat();
        this.outLng = fix.lng();
        this.outAccuracy = fix.accuracyM() == null ? null : BigDecimal.valueOf(fix.accuracyM());
        this.outMocked = fix.mocked();
        this.outDistanceM = distanceM;
        this.workedMin = (int) AttendanceRules.workedMinutes(inAt, at);
        addFlag(flag);
    }

    private void addFlag(String flag) {
        if (flag != null) {
            this.flagged = true;
            this.flagReason = flagReason == null ? flag : flagReason + "; " + flag;
        }
    }

    @Override
    public String auditEntityType() {
        return "ATTENDANCE";
    }

    @Override
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("userId", userId);
        s.put("workDate", workDate);
        s.put("status", status);
        s.put("inAt", inAt);
        s.put("inDistanceM", inDistanceM);
        s.put("minutesLate", minutesLate);
        s.put("lateReason", lateReason);
        s.put("taskId", taskId);
        s.put("outAt", outAt);
        s.put("outDistanceM", outDistanceM);
        s.put("workedMin", workedMin);
        s.put("flagged", flagged);
        s.put("flagReason", flagReason);
        return s;
    }

    public UUID getUserId() {
        return userId;
    }

    public LocalDate getWorkDate() {
        return workDate;
    }

    public AttendanceStatus getStatus() {
        return status;
    }

    public Instant getInAt() {
        return inAt;
    }

    public Integer getInDistanceM() {
        return inDistanceM;
    }

    public int getMinutesLate() {
        return minutesLate;
    }

    public String getLateReason() {
        return lateReason;
    }

    public UUID getTaskId() {
        return taskId;
    }

    public Instant getOutAt() {
        return outAt;
    }

    public Integer getOutDistanceM() {
        return outDistanceM;
    }

    public Integer getWorkedMin() {
        return workedMin;
    }

    public boolean isFlagged() {
        return flagged;
    }

    public String getFlagReason() {
        return flagReason;
    }

    public boolean isInMocked() {
        return inMocked;
    }

    public BigDecimal getInAccuracy() {
        return inAccuracy;
    }
}
