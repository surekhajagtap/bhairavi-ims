package in.bhairavi.app.cheque.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import in.bhairavi.app.shared.audit.AuditedEntity;

/**
 * One cheque leaf. Issuing is NOT done through this entity: it is a conditional UPDATE in
 * {@code ChequeLeafRepository.issue} (TRD 6.3), so two screens can never issue the same leaf.
 */
@Entity
@Table(name = "cheque_leaf")
public class ChequeLeaf extends AuditedEntity {

    @Column(name = "book_id", nullable = false, updatable = false)
    private UUID bookId;

    @Column(name = "cheque_no", nullable = false, updatable = false)
    private String chequeNo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LeafStatus status = LeafStatus.AVAILABLE;

    @Enumerated(EnumType.STRING)
    private Purpose purpose;

    @Column(name = "issued_to")
    private String issuedTo;

    private Long amount;

    @Column(name = "cheque_date")
    private LocalDate chequeDate;

    @Column(name = "maturity_date")
    private LocalDate maturityDate;

    @Column(name = "investment_id")
    private UUID investmentId;

    private String remark;

    @Enumerated(EnumType.STRING)
    private LeafColour colour;

    @Column(name = "issued_at")
    private Instant issuedAt;

    @Column(name = "issued_by")
    private UUID issuedBy;

    protected ChequeLeaf() {
    }

    public ChequeLeaf(UUID bookId, String chequeNo) {
        this.bookId = bookId;
        this.chequeNo = chequeNo;
    }

    public void changeStatus(LeafStatus to, String remark) {
        this.status = to;
        this.remark = remark;
    }

    public void colour(LeafColour colour) {
        this.colour = colour;
    }

    @Override
    public String auditEntityType() {
        return "CHEQUE_LEAF";
    }

    @Override
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("bookId", bookId);
        s.put("chequeNo", chequeNo);
        s.put("status", status);
        s.put("purpose", purpose);
        s.put("issuedTo", issuedTo);
        s.put("amount", amount);
        s.put("chequeDate", chequeDate);
        s.put("maturityDate", maturityDate);
        s.put("investmentId", investmentId);
        s.put("remark", remark);
        s.put("colour", colour);
        return s;
    }

    public UUID getBookId() {
        return bookId;
    }

    public String getChequeNo() {
        return chequeNo;
    }

    public LeafStatus getStatus() {
        return status;
    }

    public Purpose getPurpose() {
        return purpose;
    }

    public String getIssuedTo() {
        return issuedTo;
    }

    public Long getAmount() {
        return amount;
    }

    public LocalDate getChequeDate() {
        return chequeDate;
    }

    public LocalDate getMaturityDate() {
        return maturityDate;
    }

    public UUID getInvestmentId() {
        return investmentId;
    }

    public String getRemark() {
        return remark;
    }

    public LeafColour getColour() {
        return colour;
    }

    public Instant getIssuedAt() {
        return issuedAt;
    }

    public UUID getIssuedBy() {
        return issuedBy;
    }
}
