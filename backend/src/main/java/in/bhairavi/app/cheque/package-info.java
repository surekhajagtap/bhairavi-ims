/**
 * Cheque register (PRD 3.5, TRD 6.3): bank accounts, cheque books with one row per leaf, the issue-once lock,
 * statuses and colours, low-leaves warning, Excel export in the client's format. Investments issue their security
 * cheque through {@link in.bhairavi.app.cheque.ChequeFacade} in the activation transaction (INVT-05).
 * Return on cancellation / maturity (CHQ-06) is R2.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Cheques")
package in.bhairavi.app.cheque;
