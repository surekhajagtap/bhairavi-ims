package in.bhairavi.app.cheque;

import java.time.LocalDate;

/**
 * The security cheque as printed on the investment note: bank, branch, the firm's account number in full (owner,
 * 14 Dec 2026 – printed on the note only; still encrypted at rest and masked on screens), cheque number, amount (paise)
 * and date ({@code null} = BLANK). For server-side PDF use only; never return it from an API.
 */
public record SecurityChequeDetails(String bank, String branch, String accountNo, String chequeNo, Long amount,
        LocalDate chequeDate) {
}
