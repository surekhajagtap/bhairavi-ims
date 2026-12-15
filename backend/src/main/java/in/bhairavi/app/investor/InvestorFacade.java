package in.bhairavi.app.investor;

import java.util.Optional;
import java.util.UUID;

/** Public API of the investor module (used by investments, cheques and the note PDF). */
public interface InvestorFacade {

    /** Active (not deleted) investor, regardless of the caller's data scope. */
    Optional<InvestorRef> find(UUID investorId);

    /** Name, address and masked Aadhaar for the investment note; never the full Aadhaar (NFR-04). */
    Optional<InvestorNoteDetails> noteDetails(UUID investorId);

    /** The investor if the user may see it under their INVESTOR:VIEW scope (own / team / all), else empty. */
    Optional<InvestorRef> findVisible(in.bhairavi.app.shared.security.AuthUser user, UUID investorId);
}
