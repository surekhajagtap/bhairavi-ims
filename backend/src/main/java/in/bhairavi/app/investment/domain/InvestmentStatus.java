package in.bhairavi.app.investment.domain;

/**
 * INVT-08. R1 uses DRAFT → PENDING_APPROVAL → ACTIVE (and back to DRAFT on rejection); NOTICE_GIVEN, MATURED and
 * CANCELLED come with R2 (owner, 7 Dec 2026).
 */
public enum InvestmentStatus {
    DRAFT, PENDING_APPROVAL, ACTIVE, NOTICE_GIVEN, MATURED, CANCELLED
}
