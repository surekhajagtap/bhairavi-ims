package in.bhairavi.app.task.application;

import java.time.LocalDate;

import in.bhairavi.app.investor.InvestorEvents;
import in.bhairavi.app.investor.InvestorFacade;
import in.bhairavi.app.investor.InvestorRef;
import in.bhairavi.app.payout.PayoutEvents;
import in.bhairavi.app.shared.money.Money;
import in.bhairavi.app.shared.text.Texts;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Automatic to-dos (TASK-08, owner decision 7): from the morning reminders, given to the person who added the
 * investment / investor, due at office closing time of the day; a payout to-do closes by itself when the payout is
 * marked paid. Runs after the reminder or payment is saved, in its own transaction, so a problem here never stops a
 * reminder or a payment.
 */
@Component
class AutoTasks {

    static final String PAYOUT = "PAYOUT";
    static final String INVESTOR = "INVESTOR";

    private final TaskService tasks;
    private final OfficeCalendar calendar;
    private final InvestorFacade investors;

    AutoTasks(TaskService tasks, OfficeCalendar calendar, InvestorFacade investors) {
        this.tasks = tasks;
        this.calendar = calendar;
        this.investors = investors;
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void on(PayoutEvents.ReminderRaised e) {
        boolean giveBack = "MATURITY".equals(e.kind());
        String key = giveBack ? "task.auto.giveBack" : "task.auto.pay";
        String how = e.payMode() == null ? Texts.get("task.auto.howUnknown") : Texts.get("mode." + e.payMode());
        Object[] args = {name(e.investorId(), e.refNo()), Money.formatIndian(e.amount()), how, e.refNo(),
                Texts.day(e.dueDate())};
        tasks.createAuto(PAYOUT + ":" + e.payoutId(), e.ownerId(), PAYOUT, Texts.get(key + ".title", args),
                Texts.get(key + ".details", args), PAYOUT, e.payoutId(), calendar.closingTime(e.dueDate()));
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void on(PayoutEvents.Paid e) {
        tasks.closeAuto(PAYOUT, e.payoutId(), Texts.get("task.auto.paidRemark", Texts.day(e.paidOn())), e.paidBy());
    }

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    void on(InvestorEvents.OccasionToday e) {
        String key = e.occasion() == InvestorEvents.Occasion.BIRTHDAY ? "task.auto.birthday" : "task.auto.anniversary";
        LocalDate day = e.onDate();
        tasks.createAuto(e.key(), e.createdBy(), "OCCASION", Texts.get(key + ".title", name(e.investorId(), "")),
                Texts.get("task.auto.wish.details"), INVESTOR, e.investorId(), calendar.closingTime(day));
    }

    private String name(java.util.UUID investorId, String fallback) {
        return investors.find(investorId).map((InvestorRef r) -> Texts.get("line.customer", r.nameEn(), r.customerNo()))
                .orElse(fallback);
    }
}
