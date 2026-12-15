package in.bhairavi.app.payout.application;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import in.bhairavi.app.identity.IdentityFacade;
import in.bhairavi.app.identity.UserSummary;
import in.bhairavi.app.investor.InvestorFacade;
import in.bhairavi.app.investor.InvestorRef;
import in.bhairavi.app.notification.Alert;
import in.bhairavi.app.notification.NotificationEvent;
import in.bhairavi.app.notification.NotificationFacade;
import in.bhairavi.app.payout.PayoutEvents;
import in.bhairavi.app.payout.PayoutEvents.Reason;
import in.bhairavi.app.payout.domain.Payout;
import in.bhairavi.app.payout.domain.PayoutKind;
import in.bhairavi.app.payout.infra.PayoutRepository;
import in.bhairavi.app.settings.SettingsFacade;
import in.bhairavi.app.shared.text.Texts;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Payout and maturity reminders (PAY-04, PAY-05), to staff only – never to investors (NTF-04).
 * <ul>
 * <li>Morning (Settings morning time): returns due in exactly the lead days (Settings, default 2) → creator, Admins
 * and the Super Admin; maturities 2 days before and on the day → creator and Admins.</li>
 * <li>Same morning run: payouts that were due yesterday and are still not paid → creator, Admins and the Super Admin
 * (critical alert). All daily reminders go together in the morning (owner, 11 Dec 2026), not at the end of the day.</li>
 * </ul>
 * Each person gets one alert per kind per day that lists their payouts one per line, so a busy payout day (many
 * investments pay on the 6th) is one alert, not thirty. Alerts carry a per-user, per-day key, so running a job again sends nothing new.
 * Every reminded payout is also published as {@link PayoutEvents.ReminderRaised} for automatic to-dos (TASK-08).
 */
@Service
public class PayoutReminders {

    static final int MATURITY_DAYS_BEFORE = 2; // PAY-05
    private static final Set<String> ADMINS = Set.of("ADMIN", "SUPER_ADMIN");
    private static final Set<String> ADMIN_ONLY = Set.of("ADMIN");
    private static final Logger log = LoggerFactory.getLogger(PayoutReminders.class);

    private final PayoutRepository repository;
    private final IdentityFacade identity;
    private final InvestorFacade investors;
    private final NotificationFacade alerts;
    private final SettingsFacade settings;
    private final ApplicationEventPublisher events;

    PayoutReminders(PayoutRepository repository, IdentityFacade identity, InvestorFacade investors,
            NotificationFacade alerts, SettingsFacade settings, ApplicationEventPublisher events) {
        this.repository = repository;
        this.identity = identity;
        this.investors = investors;
        this.alerts = alerts;
        this.settings = settings;
        this.events = events;
    }

    /** Morning reminders for {@code today}. Returns how many payouts were reminded. */
    @Transactional
    public int morning(LocalDate today) {
        int lead = Math.max(0, settings.office().alertLeadDays());
        LocalDate dueSoon = today.plusDays(lead);
        LocalDate maturitySoon = today.plusDays(MATURITY_DAYS_BEFORE);
        Map<Reason, List<Payout>> byReason = new EnumMap<>(Reason.class);
        LocalDate yesterday = today.minusDays(1);
        for (Payout p : repository.findUnpaidDueBetween(yesterday, today.plusDays(Math.max(lead, MATURITY_DAYS_BEFORE)))) {
            Reason reason = null;
            if (p.getDueDate().equals(yesterday)) {
                reason = Reason.OVERDUE;
            } else if (p.getKind() == PayoutKind.RETURN && p.getDueDate().equals(dueSoon)) {
                reason = Reason.DUE_SOON;
            } else if (p.getKind() == PayoutKind.MATURITY && p.getDueDate().equals(today)) {
                reason = Reason.MATURITY_TODAY;
            } else if (p.getKind() == PayoutKind.MATURITY && p.getDueDate().equals(maturitySoon)) {
                reason = Reason.MATURITY_SOON;
            }
            if (reason != null) {
                byReason.computeIfAbsent(reason, r -> new ArrayList<>()).add(p);
            }
        }
        return remind(today, byReason);
    }

    // ------------------------------------------------------------------------------------------ helpers

    private int remind(LocalDate today, Map<Reason, List<Payout>> byReason) {
        Map<UUID, InvestorRef> names = new HashMap<>();
        int count = 0;
        for (Map.Entry<Reason, List<Payout>> e : byReason.entrySet()) {
            Reason reason = e.getKey();
            List<UUID> admins = identity.usersWithRoles(isMaturity(reason) ? ADMIN_ONLY : ADMINS).stream()
                    .map(UserSummary::id).toList();
            Map<UUID, List<Payout>> perUser = new LinkedHashMap<>();
            for (Payout p : e.getValue()) {
                Set<UUID> to = new LinkedHashSet<>();
                if (p.getOwnerId() != null) {
                    to.add(p.getOwnerId());
                }
                to.addAll(admins);
                to.forEach(u -> perUser.computeIfAbsent(u, k -> new ArrayList<>()).add(p));
                events.publishEvent(new PayoutEvents.ReminderRaised(reason + ":" + p.getId() + ":" + today, reason,
                        today, p.getId(), p.getInvestmentId(), p.getInvestorId(), p.getOwnerId(), p.getRefNo(),
                        p.getKind().name(), p.getDueDate(), p.getAmount(), p.getPayMode()));
                count++;
            }
            perUser.forEach((user, rows) -> send(today, reason, user, rows, names));
        }
        if (count > 0) {
            log.info("Payout reminders for {}: {}", today, count);
        }
        return count;
    }

    private void send(LocalDate today, Reason reason, UUID user, List<Payout> rows, Map<UUID, InvestorRef> names) {
        Payout first = rows.get(0);
        boolean one = rows.size() == 1;
        long total = rows.stream().mapToLong(Payout::getAmount).sum();
        String key = switch (reason) {
            case DUE_SOON -> "payout.due";
            case OVERDUE -> "payout.late";
            case MATURITY_SOON -> "maturity.soon";
            case MATURITY_TODAY -> "maturity.today";
        };
        Object[] args = {Texts.day(first.getDueDate()), name(first, names)};
        List<Alert.Line> lines = rows.stream()
                .map(p -> new Alert.Line(name(p, names), detail(p), p.getAmount(),
                        "/investments/" + p.getInvestmentId()))
                .toList();
        String message = Texts.count(key + ".message", rows.size(), args);
        String link = one ? "/investments/" + first.getInvestmentId() : listLink(today, first.getDueDate());
        Alert alert = new Alert(Texts.count(key + ".title", rows.size(), args), message, lines, one ? null : total, link);
        alerts.send(event(reason), List.of(user), alert, one ? "PAYOUT" : null, one ? first.getId() : null,
                reason + ":" + today);
    }

    /** "Note No. MOIN001/2027 · Pay by PhonePe". */
    private static String detail(Payout p) {
        String note = Texts.get("line.noteNo", p.getRefNo());
        return p.getPayMode() == null ? note : note + " · " + Texts.get("line.payBy", Texts.get("mode." + p.getPayMode()));
    }

    private String name(Payout p, Map<UUID, InvestorRef> names) {
        InvestorRef r = names.computeIfAbsent(p.getInvestorId(), id -> investors.find(id).orElse(null));
        return r == null ? p.getRefNo() : Texts.get("line.customer", r.nameEn(), r.customerNo());
    }

    /** The payouts tab that shows this due date. */
    static String listLink(LocalDate today, LocalDate due) {
        if (due.isBefore(today)) {
            return "/payouts?due=OVERDUE";
        }
        if (due.equals(today)) {
            return "/payouts?due=TODAY";
        }
        LocalDate sunday = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
        if (!due.isAfter(sunday)) {
            return "/payouts?due=WEEK";
        }
        return due.getMonth() == today.getMonth() && due.getYear() == today.getYear() ? "/payouts?due=MONTH" : "/payouts";
    }

    private static boolean isMaturity(Reason r) {
        return r == Reason.MATURITY_SOON || r == Reason.MATURITY_TODAY;
    }

    private static NotificationEvent event(Reason r) {
        return switch (r) {
            case DUE_SOON -> NotificationEvent.PAYOUT_DUE;
            case OVERDUE -> NotificationEvent.PAYOUT_OVERDUE;
            case MATURITY_SOON, MATURITY_TODAY -> NotificationEvent.MATURITY_DUE;
        };
    }
}
