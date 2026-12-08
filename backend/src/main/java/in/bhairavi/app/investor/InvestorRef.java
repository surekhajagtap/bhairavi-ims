package in.bhairavi.app.investor;

import java.util.UUID;

/** Investor summary for other modules. No PII beyond the name. */
public record InvestorRef(UUID id, String customerNo, String nameEn, String nameMr, UUID createdBy) {
}
