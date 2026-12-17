package in.bhairavi.app.cheque;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Public API of the cheque module, used by investments for the security cheque (INVT-05). */
public interface ChequeFacade {

    /** A leaf with its bank account, for showing on an investment. */
    Optional<ChequeRef> find(UUID leafId);

    /** Bank, branch, full firm account, number, amount and date of a leaf, for the investment note PDF only (INVT-06). */
    Optional<SecurityChequeDetails> securityDetails(UUID leafId);

    /**
     * Import (Super Admin): adds a cheque book, adding its bank account first if it is not in the app yet. Usual checks
     * (number range, overlap). Inside the caller's transaction. Returns the number of leaves.
     */
    int importBook(String bank, String branch, String accountNo, String ifsc, String firstNo, String lastNo);

    /**
     * Import: the unused leaf with this number (leading zeros optional), in the given account if one is given.
     * {@code IMPORT_CHEQUE_NOT_FOUND} / {@code IMPORT_CHEQUE_AMBIGUOUS} when none or several match.
     */
    UUID availableLeaf(String chequeNo, String accountNo);

    /** Leaves that can be chosen as a security cheque now (AVAILABLE, in an active bank account). */
    List<ChequeRef> available();

    /**
     * Issues the leaf as the investment's security cheque inside the caller's transaction (TRD 6.3: investment save
     * and cheque issue together). Throws 409 {@code CHEQUE_ALREADY_ISSUED} if someone issued it first.
     *
     * @param chequeDate   null = BLANK
     * @param maturityDate null = BLANK
     */
    void issueSecurityCheque(UUID leafId, UUID investmentId, String issuedTo, long amount, LocalDate chequeDate,
            LocalDate maturityDate);
}
