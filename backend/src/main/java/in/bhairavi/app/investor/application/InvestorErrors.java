package in.bhairavi.app.investor.application;

/** Stable error codes of the investor module (RFC 7807 {@code code}). */
public final class InvestorErrors {

    public static final String INVESTOR_NOT_FOUND = "INVESTOR_NOT_FOUND";
    public static final String MOBILE_INVALID = "INVESTOR_MOBILE_INVALID";
    public static final String NAME_MR_INVALID = "NAME_MR_INVALID";
    public static final String AADHAAR_INVALID = "AADHAAR_INVALID";
    public static final String PAN_INVALID = "PAN_INVALID";
    public static final String BANK_ACCOUNT_INVALID = "BANK_ACCOUNT_INVALID";
    public static final String IFSC_INVALID = "IFSC_INVALID";
    public static final String BANK_DETAILS_INCOMPLETE = "BANK_DETAILS_INCOMPLETE";
    public static final String UPI_INVALID = "UPI_INVALID";
    public static final String NOMINEE_INVALID = "NOMINEE_INVALID";
    public static final String DOC_TYPE_INVALID = "INVESTOR_DOC_TYPE_INVALID";
    public static final String DUPLICATE_QUERY_EMPTY = "DUPLICATE_QUERY_EMPTY";

    private InvestorErrors() {
    }
}
