package in.bhairavi.app.investment.domain;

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
 * An investment (INVT-01..05, 08). Terms are editable only while DRAFT; once ACTIVE only the Admin override
 * (INVT-03) changes the amount. Every change is in the activity log through {@link AuditedEntity}.
 */
@Entity
@Table(name = "investment")
public class Investment extends AuditedEntity {

    @Column(name = "ref_no")
    private String refNo;

    @Column(name = "investor_id", nullable = false, updatable = false)
    private UUID investorId;

    @Column(name = "invest_date", nullable = false)
    private LocalDate investDate;

    @Column(nullable = false)
    private long amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentMode mode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InvestmentType type;

    @Column(name = "rate_bp")
    private Integer rateBp;

    @Enumerated(EnumType.STRING)
    @Column(name = "rate_basis")
    private RateBasis rateBasis;

    @Enumerated(EnumType.STRING)
    private Frequency frequency;

    @Column(name = "custom_every")
    private Integer customEvery;

    @Enumerated(EnumType.STRING)
    @Column(name = "custom_unit")
    private PeriodUnit customUnit;

    @Column(name = "payout_day")
    private Integer payoutDay;

    @Column(name = "first_payout_date")
    private LocalDate firstPayoutDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "payout_mode")
    private PaymentMode payoutMode;

    @Column(name = "payout_amount")
    private Long payoutAmount;

    @Column(name = "payout_amount_calculated")
    private Long payoutAmountCalculated;

    @Column(name = "override_reason")
    private String overrideReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "tenure_type", nullable = false)
    private TenureType tenureType;

    @Column(name = "notice_days")
    private Integer noticeDays;

    @Column(name = "tenure_months")
    private Integer tenureMonths;

    @Column(name = "maturity_date")
    private LocalDate maturityDate;

    @Column(name = "maturity_amount")
    private Long maturityAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InvestmentStatus status = InvestmentStatus.DRAFT;

    @Column(name = "security_cheque_id")
    private UUID securityChequeId;

    private String remarks;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "decided_by")
    private UUID decidedBy;

    @Column(name = "decided_at")
    private Instant decidedAt;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    @Column(name = "activated_at")
    private Instant activatedAt;

    protected Investment() {
    }

    public Investment(UUID investorId) {
        this.investorId = investorId;
    }

    /** Staff-entered terms with the calculator's results (only while DRAFT; checked by the service). */
    public void applyTerms(Draft d, ReturnCalculator.Calculation c) {
        this.investDate = d.terms().investDate();
        this.amount = d.terms().amount();
        this.mode = d.mode();
        this.type = d.terms().type();
        this.rateBp = d.terms().rateBp();
        this.rateBasis = d.terms().rateBasis();
        this.frequency = d.terms().frequency();
        this.customEvery = d.terms().customEvery();
        this.customUnit = d.terms().customUnit();
        this.payoutDay = c.payoutDay();
        this.firstPayoutDate = c.firstPayoutDate();
        this.payoutMode = d.payoutMode();
        this.payoutAmountCalculated = c.calculatedPayout();
        this.payoutAmount = c.payoutPerPeriod();
        this.overrideReason = null; // new terms: any earlier override no longer applies
        this.tenureType = d.terms().tenureType();
        this.noticeDays = d.terms().noticeDays();
        this.tenureMonths = d.terms().tenureMonths();
        this.maturityDate = c.maturityDate();
        this.maturityAmount = type == InvestmentType.FIXED || c.maturityDate() != null ? c.maturityAmount() : null;
        this.remarks = d.remarks();
        this.securityChequeId = d.securityChequeId();
    }

    /** Terms and the non-calculated fields as entered. */
    public record Draft(ReturnCalculator.Terms terms, PaymentMode mode, PaymentMode payoutMode, String remarks,
            UUID securityChequeId) {
    }

    /** The stored terms, for recalculating the schedule (with any override). */
    public ReturnCalculator.Terms terms() {
        boolean overridden = payoutAmount != null && !payoutAmount.equals(payoutAmountCalculated);
        return new ReturnCalculator.Terms(type, amount, rateBp, rateBasis, frequency, customEvery, customUnit, payoutDay,
                investDate, firstPayoutDate, tenureType, noticeDays, tenureMonths,
                type == InvestmentType.FIXED ? maturityAmount : null, overridden ? payoutAmount : null);
    }

    public void submit(Instant at) {
        this.status = InvestmentStatus.PENDING_APPROVAL;
        this.submittedAt = at;
        this.rejectionReason = null;
    }

    public void activate(String refNo, UUID by, Instant at) {
        this.refNo = refNo;
        this.status = InvestmentStatus.ACTIVE;
        this.decidedBy = by;
        this.decidedAt = at;
        this.activatedAt = at;
        this.rejectionReason = null;
    }

    public void reject(String reason, UUID by, Instant at) {
        this.status = InvestmentStatus.DRAFT;
        this.rejectionReason = reason;
        this.decidedBy = by;
        this.decidedAt = at;
    }

    /** INVT-03: Admin changes the paid amount (per period, or the fixed-term maturity amount). */
    public void overrideAmount(long newAmount, String reason) {
        if (type == InvestmentType.FIXED) {
            this.maturityAmount = newAmount;
        } else {
            this.payoutAmount = newAmount;
        }
        this.overrideReason = reason;
    }

    @Override
    public String auditEntityType() {
        return "INVESTMENT";
    }

    @Override
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("refNo", refNo);
        s.put("investorId", investorId);
        s.put("status", status);
        s.put("investDate", investDate);
        s.put("amount", amount);
        s.put("mode", mode);
        s.put("type", type);
        s.put("rateBp", rateBp);
        s.put("rateBasis", rateBasis);
        s.put("frequency", frequency);
        s.put("customEvery", customEvery);
        s.put("customUnit", customUnit);
        s.put("payoutDay", payoutDay);
        s.put("firstPayoutDate", firstPayoutDate);
        s.put("payoutMode", payoutMode);
        s.put("payoutAmount", payoutAmount);
        s.put("payoutAmountCalculated", payoutAmountCalculated);
        s.put("overrideReason", overrideReason);
        s.put("tenureType", tenureType);
        s.put("noticeDays", noticeDays);
        s.put("tenureMonths", tenureMonths);
        s.put("maturityDate", maturityDate);
        s.put("maturityAmount", maturityAmount);
        s.put("securityChequeId", securityChequeId);
        s.put("remarks", remarks);
        s.put("rejectionReason", rejectionReason);
        return s;
    }

    public String getRefNo() {
        return refNo;
    }

    public UUID getInvestorId() {
        return investorId;
    }

    public LocalDate getInvestDate() {
        return investDate;
    }

    public long getAmount() {
        return amount;
    }

    public PaymentMode getMode() {
        return mode;
    }

    public InvestmentType getType() {
        return type;
    }

    public Integer getRateBp() {
        return rateBp;
    }

    public RateBasis getRateBasis() {
        return rateBasis;
    }

    public Frequency getFrequency() {
        return frequency;
    }

    public Integer getCustomEvery() {
        return customEvery;
    }

    public PeriodUnit getCustomUnit() {
        return customUnit;
    }

    public Integer getPayoutDay() {
        return payoutDay;
    }

    public LocalDate getFirstPayoutDate() {
        return firstPayoutDate;
    }

    public PaymentMode getPayoutMode() {
        return payoutMode;
    }

    public Long getPayoutAmount() {
        return payoutAmount;
    }

    public Long getPayoutAmountCalculated() {
        return payoutAmountCalculated;
    }

    public String getOverrideReason() {
        return overrideReason;
    }

    public TenureType getTenureType() {
        return tenureType;
    }

    public Integer getNoticeDays() {
        return noticeDays;
    }

    public Integer getTenureMonths() {
        return tenureMonths;
    }

    public LocalDate getMaturityDate() {
        return maturityDate;
    }

    public Long getMaturityAmount() {
        return maturityAmount;
    }

    public InvestmentStatus getStatus() {
        return status;
    }

    public UUID getSecurityChequeId() {
        return securityChequeId;
    }

    public String getRemarks() {
        return remarks;
    }

    public Instant getSubmittedAt() {
        return submittedAt;
    }

    public UUID getDecidedBy() {
        return decidedBy;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public Instant getActivatedAt() {
        return activatedAt;
    }
}
