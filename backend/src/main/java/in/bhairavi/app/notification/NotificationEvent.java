package in.bhairavi.app.notification;

/**
 * Alert types (NTF-02, R1 part). Critical alerts cannot be switched off by the user (NTF-03); which ones are
 * critical is a working default: overdue payouts, maturities and to-do breaches.
 */
public enum NotificationEvent {
    INVESTMENT_APPROVAL_WAITING("Investment waiting for approval", false),
    INVESTMENT_APPROVED("Investment approved", false),
    INVESTMENT_SENT_BACK("Investment sent back", false),
    PAYOUT_DUE("Payout due soon", false),
    PAYOUT_OVERDUE("Payout overdue", true),
    MATURITY_DUE("Maturity due", true),
    BIRTHDAY("Investor birthday", false),
    ANNIVERSARY("Investor wedding anniversary", false),
    TASK_ASSIGNED("New to-do for you", false),
    TASK_UPDATED("To-do finished, not possible or sent back", false),
    TASK_AMBER("To-do time almost over", false),
    TASK_BREACHED("To-do time is over", true),
    CHEQUE_BOOK_LOW("Cheque book running out", false),
    TRACKING_GAP("No location from a staff phone", false);

    private final String label;
    private final boolean critical;

    NotificationEvent(String label, boolean critical) {
        this.label = label;
        this.critical = critical;
    }

    public String label() {
        return label;
    }

    public boolean critical() {
        return critical;
    }
}
