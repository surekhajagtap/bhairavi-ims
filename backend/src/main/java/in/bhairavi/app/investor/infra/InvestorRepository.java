package in.bhairavi.app.investor.infra;

import java.util.List;
import java.util.UUID;

import in.bhairavi.app.investor.domain.Investor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface InvestorRepository extends JpaRepository<Investor, UUID>, JpaSpecificationExecutor<Investor> {

    /** Duplicate candidates by lookup hash, across all creators (the warning must not depend on scope). */
    @Query("""
            select i from Investor i where i.deletedAt is null
              and ((:mobileHash is not null and i.mobileHash = :mobileHash)
                or (:panHash is not null and i.panHash = :panHash))
              and (:exclude is null or i.id <> :exclude)
            order by i.customerNo
            """)
    List<Investor> findDuplicates(String mobileHash, String panHash, UUID exclude);

    /** Investors whose birthday or anniversary falls on this month and one of these days of the month. */
    @Query("""
            select i from Investor i where i.deletedAt is null
              and ((month(i.dob) = :month and day(i.dob) in :days)
                or (month(i.anniversary) = :month and day(i.anniversary) in :days))
            order by i.customerNo
            """)
    List<Investor> findOccasions(int month, java.util.Collection<Integer> days);
}
