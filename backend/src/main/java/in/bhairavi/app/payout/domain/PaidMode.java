package in.bhairavi.app.payout.domain;

/** How a payout was paid (PAY-02); PhonePe per the owner's decision E (9 Dec 2026). */
public enum PaidMode {
    CASH, CHEQUE, UPI, NEFT, PHONEPE
}
