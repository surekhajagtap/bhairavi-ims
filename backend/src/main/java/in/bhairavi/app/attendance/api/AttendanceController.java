package in.bhairavi.app.attendance.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import in.bhairavi.app.attendance.application.AttendanceExcel;
import in.bhairavi.app.attendance.application.AttendanceReports;
import in.bhairavi.app.attendance.application.AttendanceService;
import in.bhairavi.app.attendance.domain.Attendance;
import in.bhairavi.app.attendance.domain.AttendanceStatus;
import in.bhairavi.app.identity.IdentityFacade;
import in.bhairavi.app.identity.UserSummary;
import in.bhairavi.app.shared.security.AuthUser;
import in.bhairavi.app.shared.security.CurrentUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/attendance")
@Tag(name = "Attendance")
class AttendanceController {

    /** From the phone: GPS position, accuracy in metres, whether Android reports a mock location; reason if late. */
    record CheckRequest(@NotNull @DecimalMin("-90") @DecimalMax("90") BigDecimal lat,
            @NotNull @DecimalMin("-180") @DecimalMax("180") BigDecimal lng, @PositiveOrZero Double accuracyM,
            Boolean mocked, @Size(max = 500) String lateReason) {
    }

    record AttendanceResponse(UUID id, UUID userId, String userName, LocalDate workDate, AttendanceStatus status,
            Instant inAt, Integer inDistanceM, int minutesLate, String lateReason, UUID taskId, Instant outAt,
            Integer outDistanceM, Integer workedMin, boolean flagged, String flagReason) {
    }

    record TodayResponse(LocalDate date, boolean officeSet, boolean required, boolean workingDay, Integer radiusM,
            AttendanceResponse record) {
    }

    record BoardRowResponse(UUID userId, String name, String role, AttendanceReports.BoardState state,
            AttendanceResponse record) {
    }

    record BoardResponse(LocalDate date, AttendanceReports.DayType dayType, List<BoardRowResponse> rows) {
    }

    private final AttendanceService attendance;
    private final AttendanceReports reports;
    private final AttendanceExcel excel;
    private final IdentityFacade identity;

    AttendanceController(AttendanceService attendance, AttendanceReports reports, AttendanceExcel excel,
            IdentityFacade identity) {
        this.attendance = attendance;
        this.reports = reports;
        this.excel = excel;
        this.identity = identity;
    }

    @Operation(summary = "The day board: everyone who must check in (in my scope) and their state")
    @GetMapping("/board")
    @PreAuthorize("hasAuthority('ATTENDANCE:VIEW')")
    BoardResponse board(@RequestParam(required = false) LocalDate date) {
        AuthUser me = CurrentUser.require();
        AttendanceReports.Board b = reports.board(me, date == null ? attendance.today(me).date() : date);
        Map<UUID, String> names = new HashMap<>();
        return new BoardResponse(b.date(), b.dayType(), b.rows().stream().map(r -> new BoardRowResponse(r.userId(),
                r.name(), r.role(), r.state(), r.record() == null ? null : response(r.record(), names))).toList());
    }

    @Operation(summary = "Monthly report per person (ATT-07): present, late, out on duty, absent, hours")
    @GetMapping("/report")
    @PreAuthorize("hasAuthority('ATTENDANCE:VIEW')")
    List<AttendanceReports.MonthRow> report(@RequestParam YearMonth month) {
        return reports.month(CurrentUser.require(), month);
    }

    @Operation(summary = "Monthly report as Excel (logged as an export)")
    @GetMapping(value = "/report.xlsx", produces = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    @PreAuthorize("hasAuthority('ATTENDANCE:VIEW')")
    ResponseEntity<byte[]> reportExcel(@RequestParam YearMonth month) {
        byte[] file = excel.month(CurrentUser.require(), month);
        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"attendance-" + month + ".xlsx\"")
                .contentType(org.springframework.http.MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(file);
    }

    @Operation(summary = "Check in with GPS (ATT-02..04): inside the office circle, or outside with an outside-office to-do")
    @PostMapping("/check-in")
    @PreAuthorize("hasAuthority('ATTENDANCE:MARK')")
    ResponseEntity<AttendanceResponse> checkIn(@Valid @RequestBody CheckRequest r) {
        AuthUser me = CurrentUser.require();
        return ResponseEntity.status(HttpStatus.CREATED).body(response(attendance.checkIn(me, reading(r)), new HashMap<>()));
    }

    @Operation(summary = "Check out with location; hours worked (ATT-05)")
    @PostMapping("/check-out")
    @PreAuthorize("hasAuthority('ATTENDANCE:MARK')")
    AttendanceResponse checkOut(@Valid @RequestBody CheckRequest r) {
        return response(attendance.checkOut(CurrentUser.require(), reading(r)), new HashMap<>());
    }

    @Operation(summary = "Today for the app: office set?, must I check in?, my record")
    @GetMapping("/today")
    @PreAuthorize("hasAuthority('ATTENDANCE:MARK') or hasAuthority('ATTENDANCE:VIEW')")
    TodayResponse today() {
        AttendanceService.Today t = attendance.today(CurrentUser.require());
        return new TodayResponse(t.date(), t.officeSet(), t.required(), t.workingDay(), t.radiusM(),
                t.record() == null ? null : response(t.record(), new HashMap<>()));
    }

    @Operation(summary = "My month (ATT-07), month as yyyy-MM")
    @GetMapping("/me")
    @PreAuthorize("hasAuthority('ATTENDANCE:MARK') or hasAuthority('ATTENDANCE:VIEW')")
    List<AttendanceResponse> mine(@RequestParam YearMonth month) {
        Map<UUID, String> names = new HashMap<>();
        return attendance.month(CurrentUser.require().userId(), month).stream().map(a -> response(a, names)).toList();
    }

    @Operation(summary = "Everyone I may see on a date, or one person's month (scope OWN / TEAM / ALL)")
    @GetMapping
    @PreAuthorize("hasAuthority('ATTENDANCE:VIEW')")
    List<AttendanceResponse> list(@RequestParam(required = false) LocalDate date,
            @RequestParam(required = false) YearMonth month, @RequestParam(required = false) UUID userId) {
        AuthUser me = CurrentUser.require();
        Map<UUID, String> names = new HashMap<>();
        List<Attendance> rows = month != null
                ? attendance.month(me, userId == null ? me.userId() : userId, month)
                : attendance.day(me, date == null ? attendance.today(me).date() : date);
        return rows.stream().map(a -> response(a, names)).toList();
    }

    private static AttendanceService.Reading reading(CheckRequest r) {
        return new AttendanceService.Reading(r.lat(), r.lng(), r.accuracyM(), Boolean.TRUE.equals(r.mocked()),
                r.lateReason());
    }

    private AttendanceResponse response(Attendance a, Map<UUID, String> names) {
        String name = names.computeIfAbsent(a.getUserId(), id -> identity.findUser(id).map(UserSummary::name).orElse(""));
        return new AttendanceResponse(a.getId(), a.getUserId(), name, a.getWorkDate(), a.getStatus(), a.getInAt(),
                a.getInDistanceM(), a.getMinutesLate(), a.getLateReason(), a.getTaskId(), a.getOutAt(),
                a.getOutDistanceM(), a.getWorkedMin(), a.isFlagged(), a.getFlagReason());
    }
}
