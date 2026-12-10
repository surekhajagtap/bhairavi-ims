package in.bhairavi.app.payout.application;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Nightly payout housekeeping (IST). Locked so only one API instance runs it. */
@Component
class PayoutJobs {

    private final PayoutService payouts;

    PayoutJobs(PayoutService payouts) {
        this.payouts = payouts;
    }

    /** Just after midnight: yesterday's unpaid payouts become overdue. */
    @Scheduled(cron = "0 5 0 * * *", zone = "Asia/Kolkata")
    @SchedulerLock(name = "payout-mark-overdue")
    void markOverdue() {
        payouts.markOverdue(payouts.today());
    }
}
