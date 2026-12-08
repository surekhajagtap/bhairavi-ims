package in.bhairavi.app.investment.application;

/** Stable error codes of the investment module (RFC 7807 {@code code}). */
public final class InvestmentErrors {

    public static final String INVESTMENT_NOT_FOUND = "INVESTMENT_NOT_FOUND";
    public static final String INVESTOR_NOT_FOUND = "INVESTOR_NOT_FOUND";
    /** The terms cannot be calculated; the message says which field to fix. */
    public static final String TERMS_INVALID = "INVESTMENT_TERMS_INVALID";
    /** The action is not allowed in the investment's current status (e.g. editing an active investment). */
    public static final String STATUS_NOT_ALLOWED = "INVESTMENT_STATUS_NOT_ALLOWED";
    public static final String REASON_REQUIRED = "REASON_REQUIRED";
    /** The chosen security cheque is not (or no longer) an unused leaf. */
    public static final String CHEQUE_NOT_AVAILABLE = "CHEQUE_NOT_AVAILABLE";

    private InvestmentErrors() {
    }
}
