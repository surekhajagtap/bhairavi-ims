package in.bhairavi.app.payout.domain;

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

/** One scheduled payment of an investment (PAY-01). Never deleted; changes are in the activity log. */
@Entity
@Table(name = "payout")
public class Payout extends AuditedEntity {

    @Column(name = "investment_id", nullable = false, updatable = false)
    private UUID investmentId;

    @Column(name = "investor_id", nullable = false, updatable = false)
    private UUID investorId;

    @Column(name = "owner_id", updatable = false)
    private UUID ownerId;

    @Column(name = "ref_no", nullable = false, updatable = false)
    private String refNo;

    /** How the investor is paid (PHONEPE, UPI, NEFT, CASH, CHEQUE), from the investment. */
    @Column(name = "pay_mode")
    private String payMode;

    @Column(name = "seq_no", nullable = false, updatable = false)
    private int seqNo;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(nullable = false)
    private long amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private PayoutKind kind;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PayoutStatus status = PayoutStatus.DUE;

    @Column(name = "paid_on")
    private LocalDate paidOn;

    @Enumerated(EnumType.STRING)
    @Column(name = "paid_mode")
    private PaidMode paidMode;

    @Column(name = "paid_ref")
    private String paidRef;

    @Column(name = "paid_by")
    private UUID paidBy;

    private String remark;

    protected Payout() {
    }

    public Payout(UUID investmentId, UUID investorId, UUID ownerId, String refNo, String payMode, int seqNo,
            LocalDate dueDate, long amount, PayoutKind kind) {
        this.payMode = payMode;
        this.investmentId = investmentId;
        this.investorId = investorId;
        this.ownerId = ownerId;
        this.refNo = refNo;
        this.seqNo = seqNo;
        this.dueDate = dueDate;
        this.amount = amount;
        this.kind = kind;
    }

    public void markPaid(LocalDate on, PaidMode mode, String ref, String remark, UUID by) {
        this.status = PayoutStatus.PAID;
        this.paidOn = on;
        this.paidMode = mode;
        this.paidRef = ref;
        this.remark = remark;
        this.paidBy = by;
    }

    public void markOverdue() {
        this.status = PayoutStatus.OVERDUE;
    }

    public void changeAmount(long newAmount) {
        this.amount = newAmount;
    }

    @Override
    public String auditEntityType() {
        return "PAYOUT";
    }

    @Override
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("investmentId", investmentId);
        s.put("refNo", refNo);
        s.put("seqNo", seqNo);
        s.put("payMode", payMode);
        s.put("kind", kind);
        s.put("dueDate", dueDate);
        s.put("amount", amount);
        s.put("status", status);
        s.put("paidOn", paidOn);
        s.put("paidMode", paidMode);
        s.put("paidRef", paidRef);
        s.put("remark", remark);
        return s;
    }

    public UUID getInvestmentId() {
        return investmentId;
    }

    public UUID getInvestorId() {
        return investorId;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getRefNo() {
        return refNo;
    }

    public String getPayMode() {
        return payMode;
    }

    public int getSeqNo() {
        return seqNo;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public long getAmount() {
        return amount;
    }

    public PayoutKind getKind() {
        return kind;
    }

    public PayoutStatus getStatus() {
        return status;
    }

    public LocalDate getPaidOn() {
        return paidOn;
    }

    public PaidMode getPaidMode() {
        return paidMode;
    }

    public String getPaidRef() {
        return paidRef;
    }

    public UUID getPaidBy() {
        return paidBy;
    }

    public String getRemark() {
        return remark;
    }
}
