package in.bhairavi.app.cheque.infra;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import in.bhairavi.app.cheque.domain.ChequeLeaf;
import in.bhairavi.app.cheque.domain.LeafStatus;
import in.bhairavi.app.cheque.domain.Purpose;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ChequeLeafRepository extends JpaRepository<ChequeLeaf, UUID>, JpaSpecificationExecutor<ChequeLeaf> {

    /**
     * The issue lock (TRD 6.3, CHQ-04): only an AVAILABLE leaf at the expected version is changed. Returns 1 when this
     * call issued the leaf and 0 when it was issued (or changed) by someone else first.
     */
    @Modifying(flushAutomatically = true) // no clear: the caller's other entities (e.g. the investment) stay managed
    @Query("""
            update ChequeLeaf l set l.status = in.bhairavi.app.cheque.domain.LeafStatus.ISSUED,
                   l.purpose = :purpose, l.issuedTo = :issuedTo, l.amount = :amount, l.chequeDate = :chequeDate,
                   l.maturityDate = :maturityDate, l.investmentId = :investmentId, l.remark = :remark,
                   l.issuedAt = :at, l.issuedBy = :by, l.updatedAt = :at, l.updatedBy = :by,
                   l.version = l.version + 1
            where l.id = :id and l.status = in.bhairavi.app.cheque.domain.LeafStatus.AVAILABLE and l.version = :version
            """)
    int issue(UUID id, long version, Purpose purpose, String issuedTo, Long amount, LocalDate chequeDate,
            LocalDate maturityDate, UUID investmentId, String remark, Instant at, UUID by);

    List<ChequeLeaf> findByBookIdOrderByChequeNo(UUID bookId);

    @Query("select l.bookId, l.status, count(l) from ChequeLeaf l group by l.bookId, l.status")
    List<Object[]> countByBookAndStatus();

    List<ChequeLeaf> findByStatusOrderByChequeNo(LeafStatus status);
}
