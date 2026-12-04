package in.bhairavi.app.audit.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import in.bhairavi.app.audit.infra.AuditLogQuery;
import in.bhairavi.app.audit.infra.AuditLogQuery.Entry;
import in.bhairavi.app.shared.time.BusinessTime;
import in.bhairavi.app.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** AUD-03: Super Admin searches the activity log. Read only: no endpoint can change or delete entries. */
@RestController
@RequestMapping("/api/v1/audit-log")
@Tag(name = "Activity log")
class AuditLogController {

    private final AuditLogQuery query;

    AuditLogController(AuditLogQuery query) {
        this.query = query;
    }

    @Operation(summary = "Search by date (IST), user, entity and action; newest first")
    @GetMapping
    @PreAuthorize("hasAuthority('AUDIT:VIEW')")
    PageResponse<Entry> search(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) UUID userId,
            @RequestParam(required = false) String entity,
            @RequestParam(required = false) UUID entityId,
            @RequestParam(required = false) String action,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        Instant fromAt = from == null ? null : from.atStartOfDay(BusinessTime.IST).toInstant();
        Instant toAt = to == null ? null : to.plusDays(1).atStartOfDay(BusinessTime.IST).toInstant();
        return query.search(fromAt, toAt, userId, entity, entityId, action, Math.max(page, 0),
                Math.min(Math.max(size, 1), 200));
    }
}
