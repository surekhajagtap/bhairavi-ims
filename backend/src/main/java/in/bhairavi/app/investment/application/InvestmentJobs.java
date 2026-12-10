package in.bhairavi.app.investment.application;

import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Nightly: keep 12 months of payout rows for open-tenure investments (TRD 6.1). */
@Component
class InvestmentJobs {

    private static final Logger log = LoggerFactory.getLogger(InvestmentJobs.class);
    private final InvestmentService investments;

    InvestmentJobs(InvestmentService investments) {
        this.investments = investments;
    }

    @Scheduled(cron = "0 15 1 * * *", zone = "Asia/Kolkata")
    @SchedulerLock(name = "investment-extend-payouts")
    void extendOpenSchedules() {
        int added = investments.extendOpenSchedules();
        if (added > 0) {
            log.info("Added {} payout rows for open-tenure investments", added);
        }
    }
}
