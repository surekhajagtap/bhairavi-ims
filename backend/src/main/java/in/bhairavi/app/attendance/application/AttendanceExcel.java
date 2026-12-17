package in.bhairavi.app.attendance.application;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import in.bhairavi.app.attendance.domain.Attendance;
import in.bhairavi.app.attendance.infra.AttendanceRepository;
import in.bhairavi.app.audit.AuditFacade;
import in.bhairavi.app.shared.security.AuthUser;
import in.bhairavi.app.shared.time.BusinessTime;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** ATT-07: the monthly attendance report as Excel – a summary per person and every day's record. Logged as an export. */
@Component
public class AttendanceExcel {

    static final String[] SUMMARY = {"Name", "Role", "Working days", "Present", "Late", "Out on duty", "Absent",
            "Hours worked", "Need a look"};
    static final String[] DAYS = {"Date", "Name", "Status", "In", "Out", "Hours", "Late (min)", "Late reason",
            "Distance in (m)", "Need a look"};
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("hh:mm a");
    private static final Map<String, String> STATUS = Map.of("PRESENT", "Present", "LATE", "Late",
            "OUT_ON_DUTY", "Out on duty", "ABSENT", "Absent");

    private final AttendanceReports reports;
    private final AttendanceRepository repository;
    private final AuditFacade audit;

    AttendanceExcel(AttendanceReports reports, AttendanceRepository repository, AuditFacade audit) {
        this.reports = reports;
        this.repository = repository;
        this.audit = audit;
    }

    @Transactional
    public byte[] month(AuthUser actor, YearMonth month) {
        List<AttendanceReports.MonthRow> rows = reports.month(actor, month);
        Map<UUID, String> names = new HashMap<>();
        reports.people(actor).forEach(u -> names.put(u.id(), u.name()));
        List<Attendance> days = repository.findByWorkDateBetween(month.atDay(1), month.atEndOfMonth()).stream()
                .filter(a -> names.containsKey(a.getUserId()))
                .sorted(Comparator.comparing(Attendance::getWorkDate).thenComparing(a -> names.get(a.getUserId())))
                .toList();
        try (XSSFWorkbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle head = wb.createCellStyle();
            Font bold = wb.createFont();
            bold.setBold(true);
            head.setFont(bold);
            head.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            head.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            Sheet s = wb.createSheet("Summary " + month);
            header(s, head, SUMMARY);
            int r = 1;
            for (AttendanceReports.MonthRow m : rows) {
                Row row = s.createRow(r++);
                row.createCell(0).setCellValue(m.name());
                row.createCell(1).setCellValue(role(m.role()));
                row.createCell(2).setCellValue(m.workingDays());
                row.createCell(3).setCellValue(m.present());
                row.createCell(4).setCellValue(m.late());
                row.createCell(5).setCellValue(m.outOnDuty());
                row.createCell(6).setCellValue(m.absent());
                row.createCell(7).setCellValue(hours(m.workedMin()));
                row.createCell(8).setCellValue(m.flagged());
            }
            widths(s, SUMMARY.length);

            Sheet d = wb.createSheet("Days");
            header(d, head, DAYS);
            r = 1;
            for (Attendance a : days) {
                Row row = d.createRow(r++);
                row.createCell(0).setCellValue(DATE.format(a.getWorkDate()));
                row.createCell(1).setCellValue(names.get(a.getUserId()));
                row.createCell(2).setCellValue(STATUS.getOrDefault(a.getStatus().name(), a.getStatus().name()));
                row.createCell(3).setCellValue(a.getInAt() == null ? "" : TIME.format(a.getInAt().atZone(BusinessTime.IST)));
                row.createCell(4).setCellValue(a.getOutAt() == null ? "" : TIME.format(a.getOutAt().atZone(BusinessTime.IST)));
                row.createCell(5).setCellValue(a.getWorkedMin() == null ? "" : hours(a.getWorkedMin()));
                if (a.getMinutesLate() > 0) {
                    row.createCell(6).setCellValue(a.getMinutesLate());
                }
                row.createCell(7).setCellValue(a.getLateReason() == null ? "" : a.getLateReason());
                if (a.getInDistanceM() != null) {
                    row.createCell(8).setCellValue(a.getInDistanceM());
                }
                row.createCell(9).setCellValue(a.isFlagged() ? a.getFlagReason() : "");
            }
            widths(d, DAYS.length);
            wb.write(out);
            audit.record("EXPORT", "ATTENDANCE", null, null, Map.of("month", month.toString(), "people", rows.size()));
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void header(Sheet s, CellStyle style, String[] names) {
        Row h = s.createRow(0);
        for (int i = 0; i < names.length; i++) {
            h.createCell(i).setCellValue(names[i]);
            h.getCell(i).setCellStyle(style);
        }
        s.createFreezePane(0, 1);
    }

    private static void widths(Sheet s, int n) {
        for (int i = 0; i < n; i++) {
            s.autoSizeColumn(i);
        }
    }

    /** 645 → "10:45". */
    static String hours(long min) {
        return String.format(java.util.Locale.ROOT, "%d:%02d", min / 60, min % 60);
    }

    private static String role(String r) {
        return switch (r) {
            case "ADMIN" -> "Admin";
            case "MANAGER" -> "Manager";
            case "EMPLOYEE" -> "Employee";
            default -> r;
        };
    }
}
