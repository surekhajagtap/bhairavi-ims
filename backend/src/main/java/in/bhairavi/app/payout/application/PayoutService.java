package in.bhairavi.app.payout.application;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.criteria.Predicate;

import in.bhairavi.app.identity.IdentityFacade;
import in.bhairavi.app.payout.PayoutEvents;
import in.bhairavi.app.payout.PayoutFacade;
import in.bhairavi.app.payout.domain.PaidMode;
import in.bhairavi.app.payout.domain.Payout;
import in.bhairavi.app.payout.domain.PayoutKind;
import in.bhairavi.app.payout.domain.PayoutStatus;
import in.bhairavi.app.payout.infra.PayoutRepository;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.security.AuthUser;
import in.bhairavi.app.shared.security.DataScope;
import in.bhairavi.app.shared.time.BusinessTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Payouts (PAY-01..03). Business dates are IST. */
@Service
public class PayoutService implements PayoutFacade {

    public static final String PAYOUT_NOT_FOUND = "PAYOUT_NOT_FOUND";
    public static final String PAYOUT_ALREADY_PAID = "PAYOUT_ALREADY_PAID";
    public static final String PAID_DATE_INVALID = "PAID_DATE_INVALID";
    public static final String PAID_REF_REQUIRED = "PAID_REF_REQUIRED";
    static final String VIEW = "PAYOUT:VIEW";
    private static final Logger log = LoggerFactory.getLogger(PayoutService.class);

    /** PAY-03 lists. Today / this week (Mon–Sun) / this month show every row due then; overdue = unpaid and past. */
    public enum View { TODAY, WEEK, MONTH, OVERDUE, ALL }

    private final PayoutRepository repository;
    private final IdentityFacade identity;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    PayoutService(PayoutRepository repository, IdentityFacade identity, Clock clock, ApplicationEventPublisher events) {
        this.repository = repository;
        this.identity = identity;
        this.clock = clock;
        this.events = events;
    }

    // ------------------------------------------------------------------------------------------ PayoutFacade

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public int addSchedule(UUID investmentId, UUID investorId, UUID ownerId, String refNo, String payMode,
            List<ScheduleRow> rows) {
        Set<String> existing = new HashSet<>();
        repository.findByInvestmentId(investmentId).forEach(p -> existing.add(p.getSeqNo() + "/" + p.getKind()));
        List<Payout> added = new ArrayList<>();
        for (ScheduleRow r : rows) {
            if (existing.add(r.seq() + "/" + r.kind())) {
                added.add(new Payout(investmentId, investorId, ownerId, refNo, payMode, r.seq(), r.dueDate(), r.amount(),
                        PayoutKind.valueOf(r.kind())));
            }
        }
        repository.saveAll(added);
        return added.size();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public int changeUnpaidAmount(UUID investmentId, String kind, long amount, LocalDate from) {
        List<Payout> rows = repository.findUnpaidFrom(investmentId, PayoutKind.valueOf(kind), from);
        rows.forEach(p -> p.changeAmount(amount));
        return rows.size();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public int markPaidBefore(UUID investmentId, LocalDate upTo, String mode) {
        PaidMode m = mode == null ? PaidMode.CASH : PaidMode.valueOf(mode);
        int n = 0;
        for (Payout p : repository.findByInvestmentId(investmentId)) {
            if (p.getStatus().unpaid() && !p.getDueDate().isAfter(upTo)) {
                p.markPaid(p.getDueDate(), m, "Before the app", "Paid before the app (import)", null);
                n++;
            }
        }
        return n;
    }

    // ------------------------------------------------------------------------------------------ lists

    @Transactional(readOnly = true)
    public Page<Payout> list(AuthUser actor, View view, UUID investorId, UUID investmentId, Pageable pageable) {
        Optional<List<UUID>> owners = owners(actor);
        LocalDate today = today();
        Specification<Payout> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            owners.ifPresent(o -> p.add(root.get("ownerId").in(o)));
            if (investorId != null) {
                p.add(cb.equal(root.get("investorId"), investorId));
            }
            if (investmentId != null) {
                p.add(cb.equal(root.get("investmentId"), investmentId));
            }
            switch (view == null ? View.ALL : view) {
                case TODAY -> p.add(cb.equal(root.get("dueDate"), today));
                case WEEK -> p.add(cb.between(root.get("dueDate"), today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
                        today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))));
                case MONTH -> p.add(cb.between(root.get("dueDate"), today.withDayOfMonth(1),
                        today.with(TemporalAdjusters.lastDayOfMonth())));
                case OVERDUE -> {
                    p.add(cb.lessThan(root.get("dueDate"), today));
                    p.add(root.get("status").in(PayoutStatus.DUE, PayoutStatus.OVERDUE));
                }
                case ALL -> {
                }
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return repository.findAll(spec, pageable);
    }

    // ------------------------------------------------------------------------------------------ PAY-02

    /**
     * Marks an unpaid payout paid for its full scheduled amount (owner, 9 Dec 2026). A second save of the same row
     * (two screens) fails with 409. The date cannot be in the future; a reference is needed except for cash.
     */
    @Transactional
    public Payout markPaid(AuthUser actor, UUID id, LocalDate paidOn, PaidMode mode, String ref, String remark) {
        Payout p = inScope(actor, id);
        if (!p.getStatus().unpaid()) {
            throw ApiException.conflict(PAYOUT_ALREADY_PAID, "This payout is already marked paid.");
        }
        if (paidOn == null || paidOn.isAfter(today())) {
            throw ApiException.badRequest(PAID_DATE_INVALID, "The paid date cannot be in the future.");
        }
        String r = ref == null || ref.isBlank() ? null : ref.strip();
        if (mode != PaidMode.CASH && r == null) {
            throw ApiException.badRequest(PAID_REF_REQUIRED, mode == PaidMode.CHEQUE
                    ? "Enter the cheque number." : "Enter the UTR / transaction number.");
        }
        p.markPaid(paidOn, mode, r, remark == null || remark.isBlank() ? null : remark.strip(), actor.userId());
        repository.flush(); // @Version: a parallel save of the same row fails here
        events.publishEvent(new PayoutEvents.Paid(p.getId(), p.getInvestmentId(), p.getInvestorId(), p.getOwnerId(),
                paidOn, actor.userId()));
        return p;
    }

    /** Nightly: unpaid rows past their due date become OVERDUE. Returns how many changed. */
    @Transactional
    public int markOverdue(LocalDate today) {
        List<Payout> rows = repository.findDueBefore(today);
        rows.forEach(Payout::markOverdue);
        if (!rows.isEmpty()) {
            log.info("Marked {} payouts overdue", rows.size());
        }
        return rows.size();
    }

    public LocalDate today() {
        return BusinessTime.today(clock);
    }

    // ------------------------------------------------------------------------------------------ helpers

    private Payout inScope(AuthUser actor, UUID id) {
        Payout p = repository.findById(id).orElseThrow(PayoutService::notFound);
        Optional<List<UUID>> owners = owners(actor);
        if (owners.isPresent() && !owners.get().contains(p.getOwnerId())) {
            throw notFound();
        }
        return p;
    }

    private Optional<List<UUID>> owners(AuthUser actor) {
        DataScope scope = actor.scopeOf(VIEW).orElseThrow(() -> new AccessDeniedException(VIEW));
        return switch (scope) {
            case ALL -> Optional.empty();
            case OWN -> Optional.of(List.of(actor.userId()));
            case TEAM -> {
                List<UUID> ids = new ArrayList<>(identity.teamMemberIds(actor.userId()));
                ids.add(actor.userId());
                yield Optional.of(ids);
            }
        };
    }

    private static ApiException notFound() {
        return ApiException.notFound(PAYOUT_NOT_FOUND, "Payout not found.");
    }
}
