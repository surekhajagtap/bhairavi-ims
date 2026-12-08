package in.bhairavi.app.cheque.infra;

import java.util.List;
import java.util.UUID;

import in.bhairavi.app.cheque.domain.BankAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface BankAccountRepository extends JpaRepository<BankAccount, UUID> {

    @Query("select a from BankAccount a where a.deletedAt is null order by a.active desc, a.bank")
    List<BankAccount> findAllActiveRecords();
}
