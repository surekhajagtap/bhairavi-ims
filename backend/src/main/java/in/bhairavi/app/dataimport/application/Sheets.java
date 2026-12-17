package in.bhairavi.app.dataimport.application;

/** Sheet and column names of the import template (the file shows them as-is; matching ignores case and "*"). */
final class Sheets {

    private Sheets() {
    }

    static final String BOOKS = "Cheque books";
    static final String INVESTORS = "Investors";
    static final String INVESTMENTS = "Investments";

    static final String[] BOOK_COLS = {"Bank *", "Branch", "Account number *", "IFSC *", "First cheque no *",
            "Last cheque no *"};
    static final String[] INVESTOR_COLS = {"Name (English) *", "Name (Marathi)", "Mobile *", "Email", "Address",
            "Date of birth", "Wedding anniversary", "Aadhaar", "PAN", "Bank account", "IFSC", "UPI id"};
    static final String[] INVESTMENT_COLS = {"Investor mobile *", "Ref. No. *", "Type *", "Investment date *",
            "Amount *", "Money received by *", "Return rate %", "Rate per", "Paid every", "Payout day",
            "First payout date", "Months", "Notice days", "Amount at maturity", "Pay returns by",
            "Security cheque no *", "Cheque account number", "Returns paid up to"};

    /** "Name (English) *" → "name (english)". */
    static String key(String header) {
        return header == null ? "" : header.replace("*", "").strip().toLowerCase(java.util.Locale.ROOT);
    }
}
