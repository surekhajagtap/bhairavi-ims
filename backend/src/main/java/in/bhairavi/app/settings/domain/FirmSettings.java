package in.bhairavi.app.settings.domain;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import in.bhairavi.app.shared.audit.AuditedEntity;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** The single settings row (TRD section 4, {@code firm_settings}). */
@Entity
@Table(name = "firm_settings")
public class FirmSettings extends AuditedEntity {

    public static final String DEFAULT_NAME = "Bhairavi Investor's";

    @Column(nullable = false)
    private String name;
    private String address;
    private String phone;
    @Column(name = "registration_no")
    private String registrationNo;

    /** Proprietor printed on the investment note header and signature line (owner decision F, 9 Dec 2026). */
    @Column(name = "proprietor_name")
    private String proprietorName;

    @Column(name = "proprietor_name_mr")
    private String proprietorNameMr;

    @Column(name = "proprietor_mobile")
    private String proprietorMobile;
    @Column(name = "logo_file_id")
    private UUID logoFileId;
    @Column(name = "stamp_file_id")
    private UUID stampFileId;
    @Column(name = "signature_file_id")
    private UUID signatureFileId;

    @Column(name = "office_lat", precision = 9, scale = 6)
    private BigDecimal officeLat;
    @Column(name = "office_lng", precision = 9, scale = 6)
    private BigDecimal officeLng;
    @Column(name = "radius_m")
    private Integer radiusM;
    @Column(name = "office_start")
    private LocalTime officeStart;
    @Column(name = "office_end")
    private LocalTime officeEnd;
    @Column(name = "grace_min")
    private Integer graceMin;
    /** ISO day numbers, 1 = Monday ... 7 = Sunday. */
    @JdbcTypeCode(SqlTypes.ARRAY)
    @Column(name = "weekly_off", nullable = false, columnDefinition = "smallint[]")
    private Short[] weeklyOff = new Short[0];
    @Column(name = "alert_lead_days", nullable = false)
    private int alertLeadDays = 2;
    @Column(name = "tracking_enabled", nullable = false)
    private boolean trackingEnabled = true;

    @Column(name = "tracking_mode", nullable = false)
    private String trackingMode = "WORK_HOURS";

    @Column(name = "tracking_interval_min", nullable = false)
    private int trackingIntervalMin = 15;

    @Column(name = "tracking_retention_days", nullable = false)
    private int trackingRetentionDays = 180; // owner, 16 Dec 2026

    @Column(name = "morning_alert_time", nullable = false)
    private LocalTime morningAlertTime = LocalTime.of(9, 0);
    @Column(nullable = false)
    private boolean singleton = true;

    protected FirmSettings() {
    }

    public static FirmSettings initial() {
        FirmSettings s = new FirmSettings();
        s.name = DEFAULT_NAME;
        return s;
    }

    public void updateFirm(String name, String address, String phone, String registrationNo, UUID logoFileId,
            UUID stampFileId, UUID signatureFileId, String proprietorName, String proprietorNameMr,
            String proprietorMobile) {
        this.proprietorName = proprietorName;
        this.proprietorNameMr = proprietorNameMr;
        this.proprietorMobile = proprietorMobile;
        this.name = name;
        this.address = address;
        this.phone = phone;
        this.registrationNo = registrationNo;
        this.logoFileId = logoFileId;
        this.stampFileId = stampFileId;
        this.signatureFileId = signatureFileId;
    }

    public void updateOffice(BigDecimal lat, BigDecimal lng, int radiusM, LocalTime start, LocalTime end,
            int graceMin, Set<DayOfWeek> weeklyOff, int alertLeadDays, LocalTime morningAlertTime) {
        this.officeLat = lat;
        this.officeLng = lng;
        this.radiusM = radiusM;
        this.officeStart = start;
        this.officeEnd = end;
        this.graceMin = graceMin;
        this.weeklyOff = weeklyOff.stream().sorted().map(d -> (short) d.getValue()).toArray(Short[]::new);
        this.alertLeadDays = alertLeadDays;
        this.morningAlertTime = morningAlertTime;
    }

    public Set<DayOfWeek> weeklyOffDays() {
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        Arrays.stream(weeklyOff).forEach(d -> days.add(DayOfWeek.of(d)));
        return days;
    }

    @Override
    public String auditEntityType() {
        return "FIRM_SETTINGS";
    }

    @Override
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("name", name);
        s.put("address", address);
        s.put("phone", phone);
        s.put("registrationNo", registrationNo);
        s.put("proprietorName", proprietorName);
        s.put("proprietorNameMr", proprietorNameMr);
        s.put("proprietorMobile", proprietorMobile);
        s.put("logoFileId", logoFileId);
        s.put("stampFileId", stampFileId);
        s.put("signatureFileId", signatureFileId);
        s.put("officeLat", officeLat);
        s.put("officeLng", officeLng);
        s.put("radiusM", radiusM);
        s.put("officeStart", officeStart);
        s.put("officeEnd", officeEnd);
        s.put("graceMin", graceMin);
        s.put("weeklyOff", List.copyOf(weeklyOffDays()));
        s.put("alertLeadDays", alertLeadDays);
        s.put("morningAlertTime", morningAlertTime);
        s.put("trackingEnabled", trackingEnabled);
        s.put("trackingMode", trackingMode);
        s.put("trackingIntervalMin", trackingIntervalMin);
        s.put("trackingRetentionDays", trackingRetentionDays);
        return s;
    }

    public String getName() {
        return name;
    }

    public String getAddress() {
        return address;
    }

    public String getPhone() {
        return phone;
    }

    public String getRegistrationNo() {
        return registrationNo;
    }

    public UUID getLogoFileId() {
        return logoFileId;
    }

    public UUID getStampFileId() {
        return stampFileId;
    }

    public UUID getSignatureFileId() {
        return signatureFileId;
    }

    public BigDecimal getOfficeLat() {
        return officeLat;
    }

    public BigDecimal getOfficeLng() {
        return officeLng;
    }

    public Integer getRadiusM() {
        return radiusM;
    }

    public LocalTime getOfficeStart() {
        return officeStart;
    }

    public LocalTime getOfficeEnd() {
        return officeEnd;
    }

    public Integer getGraceMin() {
        return graceMin;
    }

    public int getAlertLeadDays() {
        return alertLeadDays;
    }

    public LocalTime getMorningAlertTime() {
        return morningAlertTime;
    }

    public String getProprietorName() {
        return proprietorName;
    }

    public String getProprietorNameMr() {
        return proprietorNameMr;
    }

    public String getProprietorMobile() {
        return proprietorMobile;
    }

    public void updateTracking(boolean enabled, String mode, int intervalMin, int retentionDays) {
        this.trackingEnabled = enabled;
        this.trackingMode = mode;
        this.trackingIntervalMin = intervalMin;
        this.trackingRetentionDays = retentionDays;
    }

    public boolean isTrackingEnabled() {
        return trackingEnabled;
    }

    public String getTrackingMode() {
        return trackingMode;
    }

    public int getTrackingIntervalMin() {
        return trackingIntervalMin;
    }

    public int getTrackingRetentionDays() {
        return trackingRetentionDays;
    }
}
