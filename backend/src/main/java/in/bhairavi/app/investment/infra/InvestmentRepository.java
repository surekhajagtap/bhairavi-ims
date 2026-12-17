package in.bhairavi.app.investment.infra;

import java.util.List;
import java.util.UUID;

import in.bhairavi.app.investment.domain.Investment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

public interface InvestmentRepository extends JpaRepository<Investment, UUID>, JpaSpecificationExecutor<Investment> {

    @Query("select i from Investment i where i.status = in.bhairavi.app.investment.domain.InvestmentStatus.ACTIVE"
            + " and i.tenureType = in.bhairavi.app.investment.domain.TenureType.OPEN")
    List<Investment> findActiveOpen();

    boolean existsByRefNo(String refNo);
}
