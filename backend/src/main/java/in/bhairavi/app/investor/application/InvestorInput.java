package in.bhairavi.app.investor.application;

import java.time.LocalDate;
import java.util.List;

import in.bhairavi.app.investor.domain.Nominee;

/**
 * Investor fields as entered. For {@code aadhaar}, {@code pan} and {@code bankAccount} on an update: {@code null}
 * keeps the stored value (users without PII:VIEW only ever see it masked), an empty string clears it, any other
 * value replaces it.
 */
public record InvestorInput(String nameEn, String nameMr, String mobile, String email, String address,
        LocalDate dob, LocalDate anniversary, String aadhaar, String pan, String bankAccount, String ifsc,
        String upiId, List<Nominee> nominees) {
}
