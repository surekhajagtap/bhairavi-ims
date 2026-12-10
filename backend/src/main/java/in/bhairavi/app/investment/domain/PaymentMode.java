package in.bhairavi.app.investment.domain;

/**
 * How money moves: the investment amount received (INVT-01 mode) and how payouts are sent (payout mode).
 * PHONEPE added on the owner's decision E (9 Dec 2026): the client's notes say returns go by PhonePe.
 */
public enum PaymentMode {
    CASH, CHEQUE, UPI, NEFT, PHONEPE
}
