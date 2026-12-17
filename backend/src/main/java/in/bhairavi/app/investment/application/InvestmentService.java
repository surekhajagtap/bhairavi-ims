package in.bhairavi.app.investment.application;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.criteria.Predicate;

import in.bhairavi.app.audit.AuditFacade;
import in.bhairavi.app.cheque.ChequeFacade;
import in.bhairavi.app.cheque.ChequeRef;
import in.bhairavi.app.identity.IdentityFacade;
import in.bhairavi.app.investment.domain.Frequency;
import in.bhairavi.app.investment.domain.Investment;
import in.bhairavi.app.investment.domain.InvestmentStatus;
import in.bhairavi.app.investment.domain.InvestmentType;
import in.bhairavi.app.investment.domain.PaymentMode;
import in.bhairavi.app.investment.domain.RateBasis;
import in.bhairavi.app.investment.domain.ReturnCalculator;
import in.bhairavi.app.investment.domain.ReturnCalculator.Calculation;
import in.bhairavi.app.investment.domain.TenureType;
import in.bhairavi.app.investment.infra.InvestmentRepository;
import in.bhairavi.app.investor.InvestorFacade;
import in.bhairavi.app.investor.InvestorRef;
import in.bhairavi.app.notification.Alert;
import in.bhairavi.app.notification.NotificationEvent;
import in.bhairavi.app.shared.text.Texts;
import in.bhairavi.app.notification.NotificationFacade;
import in.bhairavi.app.payout.PayoutFacade;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.numbering.NumberingService;
import in.bhairavi.app.shared.numbering.SequenceKey;
import in.bhairavi.app.shared.security.AuthUser;
import in.bhairavi.app.shared.security.DataScope;
import in.bhairavi.app.shared.time.BusinessTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Investments (INVT-01..05, 08) with the owner's approval rule (7 Dec 2026): staff create a DRAFT and submit it;
 * Admin / Super Admin (INVESTMENT:ACTIVATE) approve it to ACTIVE, which takes the Ref. No., or reject it with a
 * reason back to DRAFT. Holders of INVESTMENT:ACTIVATE may also activate a draft directly. Data scope by creator.
 */
@Service
public class InvestmentService implements in.bhairavi.app.investment.InvestmentFacade {

    static final String VIEW = "INVESTMENT:VIEW";
    static final String EDIT = "INVESTMENT:EDIT";
    static final String ENTITY_TYPE = "INVESTMENT";

    private final InvestmentRepository repository;
    private final InvestorFacade investors;
    private final IdentityFacade identity;
    private final NumberingService numbering;
    private final AuditFacade audit;
    private final ChequeFacade cheques;
    private final PayoutFacade payouts;
    private final NotificationFacade alerts;
    private final Clock clock;

    /** Inside this module: an investment became active (the note copy is saved after the commit). */
    record Activated(UUID investmentId) {
    }

    private final org.springframework.context.ApplicationEventPublisher events;

    InvestmentService(InvestmentRepository repository, InvestorFacade investors, IdentityFacade identity,
            NumberingService numbering, AuditFacade audit, ChequeFacade cheques, PayoutFacade payouts,
            NotificationFacade alerts, Clock clock, org.springframework.context.ApplicationEventPublisher events) {
        this.events = events;
        this.payouts = payouts;
        this.alerts = alerts;
        this.cheques = cheques;
        this.repository = repository;
        this.investors = investors;
        this.identity = identity;
        this.numbering = numbering;
        this.audit = audit;
        this.clock = clock;
    }

    /** Calculation preview (no save): what the form shows while typing. */
    public Calculation preview(ReturnCalculator.Terms terms) {
        return calculate(terms);
    }

    @Transactional
    public Investment create(AuthUser actor, UUID investorId, Investment.Draft draft) {
        investors.findVisible(actor, investorId).orElseThrow(() -> ApiException.notFound(
                InvestmentErrors.INVESTOR_NOT_FOUND, "Investor not found, or not in your list."));
        Investment investment = new Investment(investorId);
        requireAvailableCheque(draft.securityChequeId(), null);
        investment.applyTerms(draft, calculate(draft.terms()));
        return repository.save(investment);
    }

    /** Terms can change only while DRAFT (a rejected investment is a draft again). */
    @Transactional
    public Investment update(AuthUser actor, UUID id, Investment.Draft draft) {
        Investment investment = inScope(actor, EDIT, id);
        requireStatus(investment, "Only a draft can be edited. Ask an Admin to change the amount of an active investment.",
                InvestmentStatus.DRAFT);
        requireAvailableCheque(draft.securityChequeId(), investment.getSecurityChequeId());
        investment.applyTerms(draft, calculate(draft.terms()));
        return investment;
    }

    @Transactional
    public Investment submit(AuthUser actor, UUID id) {
        Investment investment = inScope(actor, EDIT, id);
        requireStatus(investment, "Only a draft can be sent for approval.", InvestmentStatus.DRAFT);
        requireSecurityCheque(investment);
        investment.submit(clock.instant());
        // NTF-02: approvers (Admin / Super Admin with INVESTMENT:ACTIVATE), not the person who sent it.
        List<UUID> approvers = alerts.usersWithPermission("INVESTMENT:ACTIVATE").stream()
                .filter(u -> !u.equals(actor.userId())).toList();
        alerts.send(NotificationEvent.INVESTMENT_APPROVAL_WAITING, approvers,
                alert(investment, "investment.waiting", actor.name()), ENTITY_TYPE, investment.getId(), null);
        return investment;
    }

    /**
     * Approve (from PENDING_APPROVAL) or activate directly (from DRAFT): takes the next MOIN / FTIN number of the
     * activation year (owner, 6 Dec 2026) in this transaction. The security cheque is locked here too (step 4).
     */
    @Transactional
    public Investment activate(AuthUser actor, UUID id) {
        Investment investment = inScope(actor, VIEW, id);
        requireStatus(investment, "This investment is already active.", InvestmentStatus.DRAFT,
                InvestmentStatus.PENDING_APPROVAL);
        requireSecurityCheque(investment);
        boolean approval = investment.getStatus() == InvestmentStatus.PENDING_APPROVAL;
        SequenceKey key = investment.getType() == InvestmentType.FIXED ? SequenceKey.FTIN : SequenceKey.MOIN;
        String refNo = numbering.next(key, BusinessTime.today(clock)).text();
        issueSecurityCheque(investment);
        investment.activate(refNo, actor.userId(), clock.instant());
        repository.flush();
        createPayouts(investment); // PAY-01: same transaction as the Ref. No. and the security cheque
        events.publishEvent(new Activated(investment.getId()));
        if (approval) {
            audit.record("APPROVE", ENTITY_TYPE, investment.getId(), null, Map.of("refNo", refNo));
            notifyCreator(investment, actor, NotificationEvent.INVESTMENT_APPROVED,
                    alert(investment, "investment.approved", actor.name()));
        }
        return investment;
    }

    private static final java.util.regex.Pattern REF = java.util.regex.Pattern.compile("^(MOIN|FTIN)(\\d{1,6})/(\\d{4})$");

    @Override
    @Transactional
    public Imported importActive(AuthUser actor, ImportedInvestment in) {
        String ref = in.refNo() == null ? "" : in.refNo().strip().toUpperCase(java.util.Locale.ROOT).replace(" ", "");
        java.util.regex.Matcher m = REF.matcher(ref);
        if (!m.matches()) {
            throw ApiException.badRequest("IMPORT_REF_INVALID", "Ref. No. must look like MOIN027/2025 or FTIN011/2025.");
        }
        if (repository.existsByRefNo(ref)) {
            throw ApiException.conflict("IMPORT_REF_EXISTS", "Ref. No. " + ref + " is already in the app.");
        }
        if (investors.find(in.investorId()).isEmpty()) {
            throw ApiException.badRequest(InvestmentErrors.INVESTOR_NOT_FOUND, "Investor not found.");
        }
        if (in.securityChequeId() == null) {
            throw ApiException.badRequest(InvestmentErrors.SECURITY_CHEQUE_REQUIRED, "The security cheque is needed.");
        }
        InvestmentType type = InvestmentType.valueOf(in.type());
        boolean open = type == InvestmentType.MONTHLY && in.tenureMonths() == null;
        ReturnCalculator.Terms terms = new ReturnCalculator.Terms(type, in.amount(), in.rateBp(),
                in.rateBasis() == null ? null : RateBasis.valueOf(in.rateBasis()),
                in.frequency() == null ? null : Frequency.valueOf(in.frequency()), null, null, in.payoutDay(),
                in.investDate(), in.firstPayoutDate(), open ? TenureType.OPEN : TenureType.FIXED_MONTHS,
                open ? (in.noticeDays() == null ? 30 : in.noticeDays()) : null, open ? null : in.tenureMonths(),
                in.maturityAmount(), null);
        Investment.Draft draft = new Investment.Draft(terms, PaymentMode.valueOf(in.mode()),
                in.payoutMode() == null ? null : PaymentMode.valueOf(in.payoutMode()), "Imported from paper records",
                in.securityChequeId());
        requireAvailableCheque(draft.securityChequeId(), null);
        Investment investment = new Investment(in.investorId());
        investment.applyTerms(draft, calculate(terms));
        repository.save(investment);
        issueSecurityCheque(investment);
        investment.activate(ref, actor.userId(), clock.instant());
        repository.flush();
        int rows = createPayouts(investment);
        int paid = in.paidUpTo() == null ? 0 : payouts.markPaidBefore(investment.getId(), in.paidUpTo(),
                investment.getPayoutMode() == null ? null : investment.getPayoutMode().name());
        numbering.continueAfter(SequenceKey.valueOf(m.group(1)), m.group(3), Long.parseLong(m.group(2)));
        audit.record("IMPORT", ENTITY_TYPE, investment.getId(), null, Map.of("refNo", ref, "payouts", rows, "markedPaid", paid));
        return new Imported(investment.getId(), rows, paid);
    }

    @Transactional
    public Investment reject(AuthUser actor, UUID id, String reason) {
        Investment investment = inScope(actor, VIEW, id);
        requireStatus(investment, "Only an investment waiting for approval can be rejected.",
                InvestmentStatus.PENDING_APPROVAL);
        investment.reject(requireReason(reason), actor.userId(), clock.instant());
        repository.flush();
        audit.record("REJECT", ENTITY_TYPE, investment.getId(), null, Map.of("reason", investment.getRejectionReason()));
        notifyCreator(investment, actor, NotificationEvent.INVESTMENT_SENT_BACK,
                alert(investment, "investment.sentBack", actor.name()));
        return investment;
    }

    /** INVT-03: Admin / Super Admin change the calculated amount with a reason; old and new go to the activity log. */
    @Transactional
    public Investment overrideAmount(AuthUser actor, UUID id, long amount, String reason) {
        Investment investment = inScope(actor, VIEW, id);
        requireStatus(investment, "This investment can no longer be changed.", InvestmentStatus.DRAFT,
                InvestmentStatus.PENDING_APPROVAL, InvestmentStatus.ACTIVE);
        if (amount <= 0) {
            throw ApiException.badRequest(InvestmentErrors.TERMS_INVALID, "The amount must be more than zero.");
        }
        if (investment.getType() == InvestmentType.FIXED && amount < investment.getAmount()) {
            throw ApiException.badRequest(InvestmentErrors.TERMS_INVALID,
                    "The maturity amount cannot be less than the amount invested.");
        }
        investment.overrideAmount(amount, requireReason(reason));
        if (investment.getStatus() == InvestmentStatus.ACTIVE) {
            // Only rows not paid yet and due from today change; paid history stays as it was.
            payouts.changeUnpaidAmount(investment.getId(),
                    investment.getType() == InvestmentType.FIXED ? "MATURITY" : "RETURN", amount, BusinessTime.today(clock));
        }
        return investment;
    }

    @Transactional(readOnly = true)
    public Investment get(AuthUser actor, UUID id) {
        return inScope(actor, VIEW, id);
    }

    /** Schedule of a saved investment from its stored terms (payout rows are stored from week 3). */
    public Calculation scheduleOf(Investment investment) {
        return calculate(investment.terms());
    }

    @Transactional(readOnly = true)
    public Page<Investment> list(AuthUser actor, InvestmentStatus status, UUID investorId, Pageable pageable) {
        Optional<List<UUID>> owners = owners(actor, VIEW);
        Specification<Investment> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            owners.ifPresent(o -> p.add(root.get("createdBy").in(o)));
            if (status != null) {
                p.add(cb.equal(root.get("status"), status));
            }
            if (investorId != null) {
                p.add(cb.equal(root.get("investorId"), investorId));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return repository.findAll(spec, pageable);
    }

    public Optional<InvestorRef> investor(UUID investorId) {
        return investors.find(investorId);
    }

    public Optional<ChequeRef> securityCheque(Investment investment) {
        return investment.getSecurityChequeId() == null ? Optional.empty() : cheques.find(investment.getSecurityChequeId());
    }

    /**
     * Nightly (TRD 6.1): every active open-tenure investment keeps payout rows for the next 12 months.
     * Returns how many rows were added.
     */
    @Transactional
    public int extendOpenSchedules() {
        int added = 0;
        for (Investment i : repository.findActiveOpen()) {
            added += createPayouts(i);
        }
        return added;
    }

    // ------------------------------------------------------------------------------------------ helpers

    private void notifyCreator(Investment i, AuthUser actor, NotificationEvent event, Alert alert) {
        if (i.getCreatedBy() != null && !i.getCreatedBy().equals(actor.userId())) {
            alerts.send(event, List.of(i.getCreatedBy()), alert, ENTITY_TYPE, i.getId(), null);
        }
    }

    /** Plain-words alert (texts in i18n/alerts.properties) with the investment as its one line. */
    private Alert alert(Investment i, String key, String person) {
        String name = investors.find(i.getInvestorId())
                .map(r -> Texts.get("line.customer", r.nameEn(), r.customerNo())).orElse("investor");
        String kind = Texts.get(i.getType() == InvestmentType.FIXED ? "investment.kind.fixed" : "investment.kind.monthly");
        String detail = i.getRefNo() == null ? kind : kind + " · " + Texts.get("line.noteNo", i.getRefNo());
        Object[] args = {name, person, i.getRefNo() == null ? "" : i.getRefNo(),
                i.getRejectionReason() == null ? "" : i.getRejectionReason()};
        return new Alert(Texts.get(key + ".title", args), Texts.get(key + ".message", args),
                List.of(new Alert.Line(name, detail, i.getAmount(), link(i))), null, link(i));
    }

    private static String link(Investment i) {
        return "/investments/" + i.getId();
    }

    /** Payout rows up to 12 months after today (or the investment date, if later); existing rows untouched. */
    private int createPayouts(Investment i) {
        java.time.LocalDate today = BusinessTime.today(clock);
        java.time.LocalDate from = i.getInvestDate().isAfter(today) ? i.getInvestDate() : today;
        Calculation c = ReturnCalculator.calculate(i.terms(), from.plusMonths(12));
        List<PayoutFacade.ScheduleRow> rows = c.schedule().stream()
                .map(r -> new PayoutFacade.ScheduleRow(r.seq(), r.dueDate(), r.amount(), r.kind().name()))
                .toList();
        return payouts.addSchedule(i.getId(), i.getInvestorId(), i.getCreatedBy(), i.getRefNo(),
                i.getPayoutMode() == null ? null : i.getPayoutMode().name(), rows);
    }

    /**
     * INVT-05 / TRD 6.3: the security cheque is issued and locked in the activation transaction; if someone issued it
     * first, activation fails with CHEQUE_ALREADY_ISSUED and nothing (not even the Ref. No.) is taken.
     * Monthly return: principal, cheque date BLANK, maturity date = maturity (BLANK when open).
     * Fixed term: maturity amount, dated the maturity date (PRD 6 acceptance: "cheque dated that day").
     */
    private void issueSecurityCheque(Investment i) {
        if (i.getSecurityChequeId() == null) {
            return;
        }
        String to = investors.find(i.getInvestorId()).map(r -> r.nameEn() + " (" + r.customerNo() + ")").orElse("Investor");
        boolean fixed = i.getType() == InvestmentType.FIXED;
        long amount = fixed ? i.getMaturityAmount() : i.getAmount();
        cheques.issueSecurityCheque(i.getSecurityChequeId(), i.getId(), to, amount,
                fixed ? i.getMaturityDate() : null, i.getMaturityDate());
    }

    private static void requireSecurityCheque(Investment i) {
        if (i.getSecurityChequeId() == null) {
            throw ApiException.badRequest(InvestmentErrors.SECURITY_CHEQUE_REQUIRED,
                    "Choose the security cheque first. It is needed before the investment can be approved.");
        }
    }

    /** A newly chosen cheque must be unused now; keeping the same cheque on an edit is always fine. */
    private void requireAvailableCheque(UUID chequeId, UUID current) {
        if (chequeId == null || chequeId.equals(current)) {
            return;
        }
        boolean available = cheques.find(chequeId).map(c -> "AVAILABLE".equals(c.status())).orElse(false);
        if (!available) {
            throw ApiException.badRequest(InvestmentErrors.CHEQUE_NOT_AVAILABLE,
                    "This cheque is not available any more. Choose another one.");
        }
    }

    private static Calculation calculate(ReturnCalculator.Terms terms) {
        try {
            return ReturnCalculator.calculate(terms);
        } catch (ReturnCalculator.InvalidTermsException e) {
            throw ApiException.badRequest(InvestmentErrors.TERMS_INVALID, e.getMessage());
        }
    }

    private static void requireStatus(Investment i, String message, InvestmentStatus... allowed) {
        for (InvestmentStatus s : allowed) {
            if (i.getStatus() == s) {
                return;
            }
        }
        throw new ApiException(HttpStatus.CONFLICT, InvestmentErrors.STATUS_NOT_ALLOWED, message);
    }

    private static String requireReason(String reason) {
        if (reason == null || reason.isBlank()) {
            throw ApiException.badRequest(InvestmentErrors.REASON_REQUIRED, "Please write the reason.");
        }
        return reason.strip();
    }

    private Investment inScope(AuthUser actor, String permission, UUID id) {
        Investment investment = repository.findById(id).orElseThrow(InvestmentService::notFound);
        Optional<List<UUID>> owners = owners(actor, permission);
        if (owners.isPresent() && !owners.get().contains(investment.getCreatedBy())) {
            throw notFound();
        }
        return investment;
    }

    private Optional<List<UUID>> owners(AuthUser actor, String permission) {
        DataScope scope = actor.scopeOf(permission).orElseThrow(() -> new AccessDeniedException(permission));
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
        return ApiException.notFound(InvestmentErrors.INVESTMENT_NOT_FOUND, "Investment not found.");
    }
}
