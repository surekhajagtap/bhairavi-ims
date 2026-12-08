package in.bhairavi.app.cheque.domain;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import in.bhairavi.app.shared.audit.AuditedEntity;
import in.bhairavi.app.shared.pii.EncryptedStringConverter;
import in.bhairavi.app.shared.pii.PiiKind;

/** The firm's bank account that cheque books belong to (CHQ-01). The account number is encrypted (NFR-04). */
@Entity
@Table(name = "bank_account")
public class BankAccount extends AuditedEntity {

    @Column(nullable = false)
    private String bank;

    private String branch;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "account_no_enc", nullable = false, updatable = false)
    private String accountNo;

    @Column(nullable = false)
    private String ifsc;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected BankAccount() {
    }

    public BankAccount(String bank, String branch, String accountNo, String ifsc) {
        this.bank = bank;
        this.branch = branch;
        this.accountNo = accountNo;
        this.ifsc = ifsc;
    }

    public void update(String bank, String branch, String ifsc, boolean active) {
        this.bank = bank;
        this.branch = branch;
        this.ifsc = ifsc;
        this.active = active;
    }

    /** e.g. "SBI · XXXXXX1234". */
    public String label() {
        return bank + " · " + PiiKind.BANK_ACCOUNT.mask(accountNo);
    }

    @Override
    public String auditEntityType() {
        return "BANK_ACCOUNT";
    }

    @Override
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("bank", bank);
        s.put("branch", branch);
        s.put("accountNo", PiiKind.BANK_ACCOUNT.mask(accountNo));
        s.put("ifsc", ifsc);
        s.put("active", active);
        s.put("deletedAt", deletedAt);
        return s;
    }

    public String getBank() {
        return bank;
    }

    public String getBranch() {
        return branch;
    }

    public String getAccountNo() {
        return accountNo;
    }

    public String getIfsc() {
        return ifsc;
    }

    public boolean isActive() {
        return active;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}
