package in.bhairavi.app.investor.domain;

/**
 * Document tags for investor uploads (INVR-03). Working default awaiting owner confirmation; adding a type is a
 * one-line change here (stored as text in {@code stored_file.doc_type}).
 */
public enum InvestorDocType {
    AADHAAR, PAN, PHOTO, CANCELLED_CHEQUE, PASSBOOK, OTHER
}
