package in.bhairavi.app.investor;

import java.util.Optional;
import java.util.UUID;

/** Public API of the investor module (used by investments, cheques and the note PDF). */
public interface InvestorFacade {

    /** Active (not deleted) investor, regardless of the caller's data scope. */
    Optional<InvestorRef> find(UUID investorId);

    /** Investor fields for the Excel import of existing records (no nominees). */
    record NewInvestor(String nameEn, String nameMr, String mobile, String email, String address,
            java.time.LocalDate dob, java.time.LocalDate anniversary, String aadhaar, String pan, String bankAccount,
            String ifsc, String upiId) {
    }

    /**
     * Import (Super Admin): creates the investor with the usual checks inside the caller's transaction. Refused with
     * {@code IMPORT_INVESTOR_EXISTS} if an investor with this mobile is already in the app (so a file is never
     * imported twice).
     */
    UUID importInvestor(in.bhairavi.app.shared.security.AuthUser actor, NewInvestor in);

    /** The investor with this mobile number, if any (any format: +91, spaces). */
    Optional<InvestorRef> findByMobile(String mobile);

    /** Name, address and masked Aadhaar for the investment note; never the full Aadhaar (NFR-04). */
    Optional<InvestorNoteDetails> noteDetails(UUID investorId);

    /** The investor if the user may see it under their INVESTOR:VIEW scope (own / team / all), else empty. */
    Optional<InvestorRef> findVisible(in.bhairavi.app.shared.security.AuthUser user, UUID investorId);
}
