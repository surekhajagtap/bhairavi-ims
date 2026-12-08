package in.bhairavi.app.investor.api;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import in.bhairavi.app.investor.application.InvestorInput;
import in.bhairavi.app.investor.application.InvestorService;
import in.bhairavi.app.investor.domain.Investor;
import in.bhairavi.app.investor.domain.Nominee;
import in.bhairavi.app.shared.pii.PiiKind;
import in.bhairavi.app.shared.security.AuthUser;
import io.swagger.v3.oas.annotations.media.Schema;

final class InvestorDtos {

    private InvestorDtos() {
    }

    record NomineeDto(@NotBlank @Size(max = 160) String name, @NotBlank @Size(max = 60) String relation,
            String mobile, int sharePercent) {

        Nominee toDomain() {
            return new Nominee(name, relation, mobile, sharePercent);
        }

        static NomineeDto of(Nominee n) {
            return new NomineeDto(n.name(), n.relation(), n.mobile(), n.sharePercent());
        }
    }

    @Schema(description = "Investor fields. On update, aadhaar / pan / bankAccount: omit (null) to keep the stored "
            + "value, empty string to clear it.")
    record InvestorRequest(
            @NotBlank @Size(max = 160) String nameEn,
            @Size(max = 160) String nameMr,
            @NotBlank String mobile,
            @Email @Size(max = 254) String email,
            @Size(max = 1000) String address,
            @Past LocalDate dob,
            @PastOrPresent LocalDate anniversary,
            String aadhaar,
            String pan,
            String bankAccount,
            String ifsc,
            @Size(max = 100) String upiId,
            @Size(max = 10) List<@Valid NomineeDto> nominees) {

        InvestorInput toInput() {
            return new InvestorInput(nameEn, nameMr, mobile, email, address, dob, anniversary, aadhaar, pan,
                    bankAccount, ifsc, upiId, nominees == null ? List.of() : nominees.stream().map(NomineeDto::toDomain)
                            .toList());
        }
    }

    @Schema(description = "aadhaar / pan / bankAccount are masked unless the caller holds PII:VIEW (piiVisible).")
    record InvestorResponse(UUID id, String customerNo, String nameEn, String nameMr, String mobile, String email,
            String address, LocalDate dob, LocalDate anniversary, String aadhaar, String pan, String bankAccount,
            String ifsc, String upiId, List<NomineeDto> nominees, boolean piiVisible, UUID createdBy,
            Instant createdAt, Instant updatedAt, Long version) {

        static InvestorResponse of(Investor i, AuthUser actor) {
            return new InvestorResponse(i.getId(), i.getCustomerNo(), i.getNameEn(), i.getNameMr(), i.getMobile(),
                    i.getEmail(), i.getAddress(), i.getDob(), i.getAnniversary(),
                    InvestorService.show(actor, PiiKind.AADHAAR, i.getAadhaar()),
                    InvestorService.show(actor, PiiKind.PAN, i.getPan()),
                    InvestorService.show(actor, PiiKind.BANK_ACCOUNT, i.getBankAccount()),
                    i.getIfsc(), i.getUpiId(), i.getNominees().stream().map(NomineeDto::of).toList(),
                    InvestorService.canSeePii(actor), i.getCreatedBy(), i.getCreatedAt(), i.getUpdatedAt(),
                    i.getVersion());
        }
    }

    /** List row: never full PII. */
    record InvestorListItem(UUID id, String customerNo, String nameEn, String nameMr, String mobile, String pan,
            Instant createdAt) {

        static InvestorListItem of(Investor i) {
            return new InvestorListItem(i.getId(), i.getCustomerNo(), i.getNameEn(), i.getNameMr(), i.getMobile(),
                    PiiKind.PAN.mask(i.getPan()), i.getCreatedAt());
        }
    }

    record DuplicateDto(UUID id, String customerNo, String nameEn, List<String> matchedOn) {

        static DuplicateDto of(InvestorService.Duplicate d) {
            return new DuplicateDto(d.id(), d.customerNo(), d.nameEn(), d.matchedOn());
        }
    }

    @Schema(description = "Saved investor and a duplicate warning (other investors with the same mobile or PAN).")
    record SavedResponse(InvestorResponse investor, List<DuplicateDto> duplicates) {
    }
}
