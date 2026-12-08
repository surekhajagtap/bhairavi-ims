package in.bhairavi.app.cheque.application;

/** Stable error codes of the cheque module (RFC 7807 {@code code}). */
public final class ChequeErrors {

    /** CHQ-04 / TRD 6.3: someone issued (or changed) this leaf first. */
    public static final String CHEQUE_ALREADY_ISSUED = "CHEQUE_ALREADY_ISSUED";
    public static final String LEAF_NOT_FOUND = "CHEQUE_NOT_FOUND";
    public static final String LEAF_CHANGED = "CHEQUE_CHANGED";
    public static final String STATUS_NOT_ALLOWED = "CHEQUE_STATUS_NOT_ALLOWED";
    public static final String REMARK_REQUIRED = "REMARK_REQUIRED";
    public static final String ISSUE_INVALID = "CHEQUE_ISSUE_INVALID";
    public static final String ACCOUNT_NOT_FOUND = "BANK_ACCOUNT_NOT_FOUND";
    public static final String ACCOUNT_EXISTS = "BANK_ACCOUNT_EXISTS";
    public static final String ACCOUNT_INACTIVE = "BANK_ACCOUNT_INACTIVE";
    public static final String ACCOUNT_NO_INVALID = "BANK_ACCOUNT_NO_INVALID";
    public static final String IFSC_INVALID = "IFSC_INVALID";
    public static final String RANGE_INVALID = "CHEQUE_RANGE_INVALID";
    public static final String RANGE_OVERLAPS = "CHEQUE_RANGE_OVERLAPS";

    private ChequeErrors() {
    }
}
