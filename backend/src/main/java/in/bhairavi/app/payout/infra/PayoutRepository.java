package in.bhairavi.app.payout.infra;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import in.bhairavi.app.payout.domain.Payout;
import in.bhairavi.app.payout.domain.PayoutKind;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface PayoutRepository extends JpaRepository<Payout, UUID>, JpaSpecificationExecutor<Payout> {

    List<Payout> findByInvestmentId(UUID investmentId);

    @Query("""
            select p from Payout p where p.investmentId = :investmentId and p.kind = :kind and p.dueDate >= :from
              and p.status in (in.bhairavi.app.payout.domain.PayoutStatus.DUE, in.bhairavi.app.payout.domain.PayoutStatus.OVERDUE)
            """)
    List<Payout> findUnpaidFrom(UUID investmentId, PayoutKind kind, LocalDate from);

    /** Unpaid rows due between the two dates (both inclusive), by due date. */
    @Query("""
            select p from Payout p where p.dueDate between :from and :to
              and p.status in (in.bhairavi.app.payout.domain.PayoutStatus.DUE, in.bhairavi.app.payout.domain.PayoutStatus.OVERDUE)
            order by p.dueDate, p.refNo
            """)
    List<Payout> findUnpaidDueBetween(LocalDate from, LocalDate to);

    @Query("select p from Payout p where p.status = in.bhairavi.app.payout.domain.PayoutStatus.DUE and p.dueDate < :today")
    List<Payout> findDueBefore(LocalDate today);
}
