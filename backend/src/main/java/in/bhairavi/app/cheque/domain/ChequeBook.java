package in.bhairavi.app.cheque.domain;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import in.bhairavi.app.shared.audit.AuditedEntity;

/** A cheque book: first and last number; one {@link ChequeLeaf} per number (CHQ-02). */
@Entity
@Table(name = "cheque_book")
public class ChequeBook extends AuditedEntity {

    @Column(name = "bank_account_id", nullable = false, updatable = false)
    private UUID bankAccountId;

    @Column(name = "first_no", nullable = false, updatable = false)
    private String firstNo;

    @Column(name = "last_no", nullable = false, updatable = false)
    private String lastNo;

    @Column(name = "leaf_count", nullable = false, updatable = false)
    private int leafCount;

    protected ChequeBook() {
    }

    public ChequeBook(UUID bankAccountId, String firstNo, String lastNo, int leafCount) {
        this.bankAccountId = bankAccountId;
        this.firstNo = firstNo;
        this.lastNo = lastNo;
        this.leafCount = leafCount;
    }

    /** "6276-6325", the block title in the client's Excel register. */
    public String range() {
        return firstNo + "-" + lastNo;
    }

    @Override
    public String auditEntityType() {
        return "CHEQUE_BOOK";
    }

    @Override
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("bankAccountId", bankAccountId);
        s.put("firstNo", firstNo);
        s.put("lastNo", lastNo);
        s.put("leafCount", leafCount);
        return s;
    }

    public UUID getBankAccountId() {
        return bankAccountId;
    }

    public String getFirstNo() {
        return firstNo;
    }

    public String getLastNo() {
        return lastNo;
    }

    public int getLeafCount() {
        return leafCount;
    }
}
