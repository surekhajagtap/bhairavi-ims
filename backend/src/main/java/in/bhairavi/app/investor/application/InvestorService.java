package in.bhairavi.app.investor.application;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.criteria.Predicate;

import in.bhairavi.app.audit.AuditFacade;
import in.bhairavi.app.files.FileInfo;
import in.bhairavi.app.files.FilesFacade;
import in.bhairavi.app.identity.IdentityFacade;
import in.bhairavi.app.investor.InvestorFacade;
import in.bhairavi.app.investor.InvestorRef;
import in.bhairavi.app.investor.domain.Investor;
import in.bhairavi.app.investor.domain.InvestorDocType;
import in.bhairavi.app.investor.domain.Nominee;
import in.bhairavi.app.investor.infra.InvestorRepository;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.numbering.NumberingService;
import in.bhairavi.app.shared.numbering.SequenceKey;
import in.bhairavi.app.shared.pii.PiiHasher;
import in.bhairavi.app.shared.pii.PiiKind;
import in.bhairavi.app.shared.security.AuthUser;
import in.bhairavi.app.shared.security.DataScope;
import in.bhairavi.app.shared.time.BusinessTime;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Investors (INVR-01, 02, 03, 05, 06). Data scope from the caller's permission: OWN = investors they created,
 * TEAM = created by them or their team, ALL = everyone. Out-of-scope investors look "not found".
 */
@Service
public class InvestorService implements InvestorFacade {

    public static final String ENTITY_TYPE = "INVESTOR";
    static final String VIEW = "INVESTOR:VIEW";
    static final String EDIT = "INVESTOR:EDIT";
    static final String PII_VIEW = "PII:VIEW";

    /** Saved investor plus other investors with the same mobile or PAN (INVR-02 warning, never a block). */
    public record Saved(Investor investor, List<Duplicate> duplicates) {
    }

    public record Duplicate(UUID id, String customerNo, String nameEn, List<String> matchedOn) {
    }

    private final InvestorRepository repository;
    private final NumberingService numbering;
    private final PiiHasher hasher;
    private final IdentityFacade identity;
    private final FilesFacade files;
    private final AuditFacade audit;
    private final Clock clock;

    InvestorService(InvestorRepository repository, NumberingService numbering, PiiHasher hasher,
            IdentityFacade identity, FilesFacade files, AuditFacade audit, Clock clock) {
        this.repository = repository;
        this.numbering = numbering;
        this.hasher = hasher;
        this.identity = identity;
        this.files = files;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional
    public Saved create(AuthUser actor, InvestorInput in) {
        Investor.Details details = details(in, null);
        String customerNo = numbering.next(SequenceKey.CUST, BusinessTime.today(clock)).text();
        Investor investor = new Investor(customerNo);
        investor.apply(details);
        repository.save(investor);
        return new Saved(investor, duplicatesOf(details.mobileHash(), details.panHash(), investor.getId()));
    }

    @Transactional
    public Saved update(AuthUser actor, UUID id, InvestorInput in) {
        Investor investor = inScope(actor, EDIT, id);
        Investor.Details details = details(in, investor);
        investor.apply(details);
        return new Saved(investor, duplicatesOf(details.mobileHash(), details.panHash(), investor.getId()));
    }

    /**
     * One investor in the caller's scope. With PII:VIEW the full Aadhaar / PAN / account number is returned and the
     * view is written to the activity log (AUD-01 "view of sensitive data").
     */
    @Transactional
    public Investor get(AuthUser actor, UUID id) {
        Investor investor = inScope(actor, VIEW, id);
        if (canSeePii(actor) && hasPii(investor)) {
            audit.record("VIEW_SENSITIVE", ENTITY_TYPE, investor.getId());
        }
        return investor;
    }

    @Transactional(readOnly = true)
    public Page<Investor> list(AuthUser actor, String q, Pageable pageable) {
        Optional<List<UUID>> owners = owners(actor, VIEW);
        Specification<Investor> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(cb.isNull(root.get("deletedAt")));
            owners.ifPresent(o -> p.add(root.get("createdBy").in(o)));
            if (q != null && !q.isBlank()) {
                String like = "%" + q.strip().toLowerCase(Locale.ROOT).replace("%", "\\%").replace("_", "\\_") + "%";
                p.add(cb.or(cb.like(cb.lower(root.get("nameEn")), like, '\\'),
                        cb.like(cb.lower(cb.coalesce(root.get("nameMr"), "")), like, '\\'),
                        cb.like(cb.lower(root.get("customerNo")), like, '\\'),
                        cb.like(root.get("mobile"), like, '\\')));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return repository.findAll(spec, pageable);
    }

    /** INVR-02: investors with this mobile or PAN, across all creators. Only names and customer numbers are shown. */
    @Transactional(readOnly = true)
    public List<Duplicate> duplicates(String mobile, String pan, UUID excludeId) {
        String mobileHash = InvestorRules.blank(mobile) ? null : hasher.hash(PiiKind.MOBILE, InvestorRules.mobile(mobile));
        String panHash = InvestorRules.blank(pan) ? null : hasher.hash(PiiKind.PAN, InvestorRules.pan(pan));
        if (mobileHash == null && panHash == null) {
            throw ApiException.badRequest(InvestorErrors.DUPLICATE_QUERY_EMPTY, "Give a mobile number or a PAN.");
        }
        return duplicatesOf(mobileHash, panHash, excludeId);
    }

    /** INVR-03: upload a document as the next version of its type. Needs edit rights on the investor. */
    @Transactional
    public FileInfo uploadDocument(AuthUser actor, UUID id, String docType, MultipartFile file) {
        Investor investor = inScope(actor, EDIT, id);
        return files.uploadFor(file, ENTITY_TYPE, investor.getId(), docType(docType).name());
    }

    /** Soft-deletes a document of an investor the caller may edit; the older version (if any) becomes current. */
    @Transactional
    public void deleteDocument(AuthUser actor, UUID id, UUID fileId) {
        Investor investor = inScope(actor, EDIT, id);
        files.deleteFor(ENTITY_TYPE, investor.getId(), fileId);
    }

    @Transactional(readOnly = true)
    public List<FileInfo> documents(AuthUser actor, UUID id) {
        Investor investor = inScope(actor, VIEW, id);
        return files.listFor(ENTITY_TYPE, investor.getId());
    }

    public static boolean canSeePii(AuthUser actor) {
        return actor.has(PII_VIEW);
    }

    // ------------------------------------------------------------------------------------------ InvestorFacade

    @Override
    @Transactional(readOnly = true)
    public Optional<InvestorRef> find(UUID investorId) {
        return repository.findById(investorId).filter(i -> i.getDeletedAt() == null)
                .map(i -> new InvestorRef(i.getId(), i.getCustomerNo(), i.getNameEn(), i.getNameMr(), i.getCreatedBy()));
    }

    @Override
    @Transactional
    public UUID importInvestor(AuthUser actor, in.bhairavi.app.investor.InvestorFacade.NewInvestor n) {
        findByMobile(n.mobile()).ifPresent(existing -> {
            throw ApiException.conflict("IMPORT_INVESTOR_EXISTS",
                    "An investor with this mobile is already in the app (" + existing.customerNo() + ").");
        });
        return create(actor, new InvestorInput(n.nameEn(), n.nameMr(), n.mobile(), n.email(), n.address(), n.dob(),
                n.anniversary(), n.aadhaar(), n.pan(), n.bankAccount(), n.ifsc(), n.upiId(), List.of())).investor().getId();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<InvestorRef> findByMobile(String mobile) {
        if (InvestorRules.blank(mobile)) {
            return Optional.empty();
        }
        String m;
        try {
            m = InvestorRules.mobile(mobile);
        } catch (ApiException e) {
            return Optional.empty();
        }
        return repository.findDuplicates(hasher.hash(PiiKind.MOBILE, m), null, null).stream().findFirst()
                .map(i -> new InvestorRef(i.getId(), i.getCustomerNo(), i.getNameEn(), i.getNameMr(), i.getCreatedBy()));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<in.bhairavi.app.investor.InvestorNoteDetails> noteDetails(UUID investorId) {
        return repository.findById(investorId).filter(i -> i.getDeletedAt() == null)
                .map(i -> new in.bhairavi.app.investor.InvestorNoteDetails(i.getNameEn(), i.getNameMr(), i.getAddress(),
                        i.getAadhaar() == null ? null : in.bhairavi.app.shared.pii.PiiKind.AADHAAR.mask(i.getAadhaar())));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<InvestorRef> findVisible(AuthUser user, UUID investorId) {
        if (user.scopeOf(VIEW).isEmpty()) {
            return Optional.empty();
        }
        try {
            Investor i = inScope(user, VIEW, investorId);
            return Optional.of(new InvestorRef(i.getId(), i.getCustomerNo(), i.getNameEn(), i.getNameMr(), i.getCreatedBy()));
        } catch (ApiException notFound) {
            return Optional.empty();
        }
    }

    // ------------------------------------------------------------------------------------------ helpers

    private Investor.Details details(InvestorInput in, Investor existing) {
        String mobile = InvestorRules.mobile(in.mobile());
        String aadhaar = keepOrReplace(in.aadhaar(), existing == null ? null : existing.getAadhaar(),
                InvestorRules::aadhaar);
        String pan = keepOrReplace(in.pan(), existing == null ? null : existing.getPan(), InvestorRules::pan);
        String bankAccount = keepOrReplace(in.bankAccount(), existing == null ? null : existing.getBankAccount(),
                InvestorRules::bankAccount);
        String ifsc = InvestorRules.ifsc(in.ifsc());
        InvestorRules.bankDetailsTogether(bankAccount, ifsc);
        List<Nominee> nominees = InvestorRules.nominees(in.nominees());
        return new Investor.Details(in.nameEn().strip(), InvestorRules.nameMr(in.nameMr()), mobile,
                hasher.hash(PiiKind.MOBILE, mobile), InvestorRules.trimToNull(in.email()),
                InvestorRules.trimToNull(in.address()), in.dob(), in.anniversary(), aadhaar, pan,
                hasher.hash(PiiKind.PAN, pan), bankAccount, ifsc, InvestorRules.upi(in.upiId()),
                nominees);
    }

    /** null keeps the stored value, blank clears it, anything else is validated and replaces it. */
    private static String keepOrReplace(String input, String stored, java.util.function.UnaryOperator<String> rule) {
        if (input == null) {
            return stored;
        }
        return input.isBlank() ? null : rule.apply(input);
    }

    private List<Duplicate> duplicatesOf(String mobileHash, String panHash, UUID excludeId) {
        return repository.findDuplicates(mobileHash, panHash, excludeId).stream().map(i -> {
            List<String> on = new ArrayList<>();
            if (mobileHash != null && mobileHash.equals(i.getMobileHash())) {
                on.add("MOBILE");
            }
            if (panHash != null && panHash.equals(i.getPanHash())) {
                on.add("PAN");
            }
            return new Duplicate(i.getId(), i.getCustomerNo(), i.getNameEn(), on);
        }).toList();
    }

    private Investor inScope(AuthUser actor, String permission, UUID id) {
        Investor investor = repository.findById(id).filter(i -> i.getDeletedAt() == null)
                .orElseThrow(InvestorService::notFound);
        Optional<List<UUID>> owners = owners(actor, permission);
        if (owners.isPresent() && !owners.get().contains(investor.getCreatedBy())) {
            throw notFound(); // do not reveal that it exists
        }
        return investor;
    }

    /** Creators whose investors the caller may see; empty means no filter (ALL). */
    private Optional<List<UUID>> owners(AuthUser actor, String permission) {
        DataScope scope = actor.scopeOf(permission).orElseThrow(() -> new AccessDeniedException(permission));
        return switch (scope) {
            case ALL -> Optional.empty();
            case OWN -> Optional.of(List.of(actor.userId()));
            case TEAM -> {
                List<UUID> ids = new ArrayList<>(identity.teamMemberIds(actor.userId()));
                ids.add(actor.userId());
                yield Optional.of(ids);
            }
        };
    }

    private static boolean hasPii(Investor i) {
        return i.getAadhaar() != null || i.getPan() != null || i.getBankAccount() != null;
    }

    private static InvestorDocType docType(String raw) {
        String code = raw == null ? "" : raw.strip().toUpperCase(Locale.ROOT);
        return Arrays.stream(InvestorDocType.values()).filter(t -> t.name().equals(code)).findFirst()
                .orElseThrow(() -> ApiException.badRequest(InvestorErrors.DOC_TYPE_INVALID,
                        "Document type must be one of " + Arrays.toString(InvestorDocType.values()) + "."));
    }

    private static ApiException notFound() {
        return ApiException.notFound(InvestorErrors.INVESTOR_NOT_FOUND, "Investor not found.");
    }

    /** Masked or full value of a PII field for this caller. */
    public static String show(AuthUser actor, PiiKind kind, String value) {
        return canSeePii(actor) ? value : kind.mask(value);
    }
}
