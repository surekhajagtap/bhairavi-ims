package in.bhairavi.app.investor.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import in.bhairavi.app.shared.audit.AuditedEntity;
import in.bhairavi.app.shared.pii.EncryptedStringConverter;
import in.bhairavi.app.shared.pii.PiiKind;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Investor master record (INVR-01). Aadhaar, PAN and bank account number are encrypted by
 * {@link EncryptedStringConverter} and held here in plain form only in memory; the audit snapshot masks them.
 */
@Entity
@Table(name = "investor")
public class Investor extends AuditedEntity {

    @Column(name = "customer_no", nullable = false, updatable = false)
    private String customerNo;

    @Column(name = "name_en", nullable = false)
    private String nameEn;

    @Column(name = "name_mr")
    private String nameMr;

    @Column(nullable = false)
    private String mobile;

    @Column(name = "mobile_hash", nullable = false)
    private String mobileHash;

    private String email;

    private String address;

    private LocalDate dob;

    private LocalDate anniversary;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "aadhaar_enc")
    private String aadhaar;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "pan_enc")
    private String pan;

    @Column(name = "pan_hash")
    private String panHash;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "bank_account_enc")
    private String bankAccount;

    private String ifsc;

    @Column(name = "upi_id")
    private String upiId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "nominee_json", nullable = false)
    private List<Nominee> nominees = new ArrayList<>();

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Investor() {
    }

    public Investor(String customerNo) {
        this.customerNo = customerNo;
    }

    /** All editable fields at once; the service has already normalised and validated them. */
    public void apply(Details d) {
        this.nameEn = d.nameEn();
        this.nameMr = d.nameMr();
        this.mobile = d.mobile();
        this.mobileHash = d.mobileHash();
        this.email = d.email();
        this.address = d.address();
        this.dob = d.dob();
        this.anniversary = d.anniversary();
        this.aadhaar = d.aadhaar();
        this.pan = d.pan();
        this.panHash = d.panHash();
        this.bankAccount = d.bankAccount();
        this.ifsc = d.ifsc();
        this.upiId = d.upiId();
        this.nominees = new ArrayList<>(d.nominees());
    }

    /** Normalised field values for {@link #apply(Details)}. */
    public record Details(String nameEn, String nameMr, String mobile, String mobileHash, String email,
            String address, LocalDate dob, LocalDate anniversary, String aadhaar, String pan, String panHash,
            String bankAccount, String ifsc, String upiId, List<Nominee> nominees) {
    }

    @Override
    public String auditEntityType() {
        return "INVESTOR";
    }

    @Override
    public Map<String, Object> auditSnapshot() {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("customerNo", customerNo);
        s.put("nameEn", nameEn);
        s.put("nameMr", nameMr);
        s.put("mobile", mobile);
        s.put("email", email);
        s.put("address", address);
        s.put("dob", dob);
        s.put("anniversary", anniversary);
        s.put("aadhaar", PiiKind.AADHAAR.mask(aadhaar)); // never the full value in the log (NFR-04)
        s.put("pan", PiiKind.PAN.mask(pan));
        s.put("bankAccount", PiiKind.BANK_ACCOUNT.mask(bankAccount));
        s.put("ifsc", ifsc);
        s.put("upiId", upiId);
        s.put("nominees", List.copyOf(nominees));
        s.put("deletedAt", deletedAt);
        return s;
    }

    public String getCustomerNo() {
        return customerNo;
    }

    public String getNameEn() {
        return nameEn;
    }

    public String getNameMr() {
        return nameMr;
    }

    public String getMobile() {
        return mobile;
    }

    public String getEmail() {
        return email;
    }

    public String getAddress() {
        return address;
    }

    public LocalDate getDob() {
        return dob;
    }

    public LocalDate getAnniversary() {
        return anniversary;
    }

    public String getAadhaar() {
        return aadhaar;
    }

    public String getPan() {
        return pan;
    }

    public String getBankAccount() {
        return bankAccount;
    }

    public String getIfsc() {
        return ifsc;
    }

    public String getUpiId() {
        return upiId;
    }

    public String getMobileHash() {
        return mobileHash;
    }

    public String getPanHash() {
        return panHash;
    }

    public List<Nominee> getNominees() {
        return List.copyOf(nominees);
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}
