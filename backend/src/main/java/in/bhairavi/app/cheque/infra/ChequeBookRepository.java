package in.bhairavi.app.cheque.infra;

import java.util.List;
import java.util.UUID;

import in.bhairavi.app.cheque.domain.ChequeBook;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ChequeBookRepository extends JpaRepository<ChequeBook, UUID> {

    List<ChequeBook> findByBankAccountId(UUID bankAccountId);
}
