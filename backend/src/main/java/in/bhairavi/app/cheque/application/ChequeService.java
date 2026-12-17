package in.bhairavi.app.cheque.application;

import java.math.BigInteger;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;

import in.bhairavi.app.audit.AuditFacade;
import in.bhairavi.app.cheque.ChequeFacade;
import in.bhairavi.app.cheque.ChequeRef;
import in.bhairavi.app.cheque.domain.BankAccount;
import in.bhairavi.app.cheque.domain.ChequeBook;
import in.bhairavi.app.cheque.domain.ChequeLeaf;
import in.bhairavi.app.cheque.domain.LeafColour;
import in.bhairavi.app.cheque.domain.LeafStatus;
import in.bhairavi.app.cheque.domain.Purpose;
import in.bhairavi.app.cheque.infra.BankAccountRepository;
import in.bhairavi.app.cheque.infra.ChequeBookRepository;
import in.bhairavi.app.cheque.infra.ChequeLeafRepository;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.id.UuidV7;
import in.bhairavi.app.shared.pii.PiiKind;
import in.bhairavi.app.shared.security.CurrentActor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Cheque register (CHQ-01..05, 07, 08) and the security-cheque issue for investments (INVT-05). */
@Service
public class ChequeService implements ChequeFacade {

    /** CHQ-08: warn when a book has fewer than this many unused leaves. */
    public static final int LOW_LEAVES = 5;
    static final int MAX_LEAVES_PER_BOOK = 500;
    private static final Pattern DIGITS = Pattern.compile("\\d{1,10}");
    private static final Pattern IFSC = Pattern.compile("[A-Z]{4}0[A-Z0-9]{6}");
    private static final Pattern ACCOUNT = Pattern.compile("\\d{9,18}");

    /** A book with its counts per status and the low-leaves flag. */
    public record BookView(ChequeBook book, BankAccount account, Map<LeafStatus, Long> counts) {
        public long available() {
            return counts.getOrDefault(LeafStatus.AVAILABLE, 0L);
        }

        public boolean lowLeaves() {
            return available() < LOW_LEAVES;
        }
    }

    /** Details typed in the issue dialog (CHQ-03). Null dates are printed as BLANK. */
    public record IssueCommand(Purpose purpose, String issuedTo, Long amount, LocalDate chequeDate,
            LocalDate maturityDate, String remark, Long version) {
    }

    private final BankAccountRepository accounts;
    private final ChequeBookRepository books;
    private final ChequeLeafRepository leaves;
    private final JdbcClient jdbc;
    private final AuditFacade audit;
    private final Clock clock;
    private final EntityManager em;

    ChequeService(BankAccountRepository accounts, ChequeBookRepository books, ChequeLeafRepository leaves,
            JdbcClient jdbc, AuditFacade audit, Clock clock, EntityManager em) {
        this.em = em;
        this.accounts = accounts;
        this.books = books;
        this.leaves = leaves;
        this.jdbc = jdbc;
        this.audit = audit;
        this.clock = clock;
    }

    // ------------------------------------------------------------------------------------------ bank accounts

    @Transactional(readOnly = true)
    public List<BankAccount> accounts() {
        return accounts.findAllActiveRecords();
    }

    @Transactional
    public BankAccount createAccount(String bank, String branch, String accountNo, String ifsc) {
        String number = PiiKind.BANK_ACCOUNT.normalise(accountNo);
        if (number == null || !ACCOUNT.matcher(number).matches()) {
            throw ApiException.badRequest(ChequeErrors.ACCOUNT_NO_INVALID, "Account number must be 9 to 18 digits.");
        }
        boolean exists = accounts.findAllActiveRecords().stream().anyMatch(a -> a.getAccountNo().equals(number));
        if (exists) {
            throw ApiException.conflict(ChequeErrors.ACCOUNT_EXISTS, "This bank account is already added.");
        }
        return accounts.save(new BankAccount(bank.strip(), trim(branch), number, ifsc(ifsc)));
    }

    @Transactional
    public BankAccount updateAccount(UUID id, String bank, String branch, String ifsc, boolean active) {
        BankAccount a = account(id);
        a.update(bank.strip(), trim(branch), ifsc(ifsc), active);
        return a;
    }

    // ------------------------------------------------------------------------------------------ books

    @Transactional(readOnly = true)
    public List<BookView> books(UUID bankAccountId) {
        Map<UUID, BankAccount> byId = accounts.findAll().stream().collect(Collectors.toMap(BankAccount::getId, Function.identity()));
        Map<UUID, Map<LeafStatus, Long>> counts = new HashMap<>();
        for (Object[] row : leaves.countByBookAndStatus()) {
            counts.computeIfAbsent((UUID) row[0], k -> new EnumMap<>(LeafStatus.class)).put((LeafStatus) row[1], (Long) row[2]);
        }
        List<ChequeBook> list = bankAccountId == null ? books.findAll() : books.findByBankAccountId(bankAccountId);
        return list.stream()
                .sorted((x, y) -> {
                    int c = byId.get(x.getBankAccountId()).getBank().compareTo(byId.get(y.getBankAccountId()).getBank());
                    return c != 0 ? c : new BigInteger(x.getFirstNo()).compareTo(new BigInteger(y.getFirstNo()));
                })
                .map(b -> new BookView(b, byId.get(b.getBankAccountId()), counts.getOrDefault(b.getId(), Map.of())))
                .toList();
    }

    /**
     * CHQ-02: a book from first to last number with one leaf per number. Numbers keep their width (leading zeros);
     * a range that overlaps another book of the same account is refused.
     */
    @Transactional
    public BookView createBook(UUID bankAccountId, String first, String last) {
        BankAccount a = account(bankAccountId);
        if (!a.isActive()) {
            throw ApiException.badRequest(ChequeErrors.ACCOUNT_INACTIVE, "This bank account is marked inactive.");
        }
        String f = first == null ? "" : first.strip();
        String l = last == null ? "" : last.strip();
        if (!DIGITS.matcher(f).matches() || !DIGITS.matcher(l).matches()) {
            throw ApiException.badRequest(ChequeErrors.RANGE_INVALID, "Cheque numbers are digits only, e.g. 006276.");
        }
        BigInteger from = new BigInteger(f);
        BigInteger to = new BigInteger(l);
        if (to.compareTo(from) < 0) {
            throw ApiException.badRequest(ChequeErrors.RANGE_INVALID, "The last number must be after the first.");
        }
        long count = to.subtract(from).longValueExact() + 1;
        if (count > MAX_LEAVES_PER_BOOK) {
            throw ApiException.badRequest(ChequeErrors.RANGE_INVALID,
                    "A book can have at most " + MAX_LEAVES_PER_BOOK + " leaves. Check the numbers.");
        }
        for (ChequeBook other : books.findByBankAccountId(bankAccountId)) {
            BigInteger of = new BigInteger(other.getFirstNo());
            BigInteger ol = new BigInteger(other.getLastNo());
            if (from.compareTo(ol) <= 0 && to.compareTo(of) >= 0) {
                throw ApiException.conflict(ChequeErrors.RANGE_OVERLAPS,
                        "These numbers overlap the book " + other.range() + " of this account.");
            }
        }
        int width = Math.max(f.length(), l.length());
        ChequeBook book = books.save(new ChequeBook(bankAccountId, pad(from, width), pad(to, width), (int) count));
        List<ChequeLeaf> created = new ArrayList<>();
        for (BigInteger n = from; n.compareTo(to) <= 0; n = n.add(BigInteger.ONE)) {
            created.add(new ChequeLeaf(book.getId(), pad(n, width)));
        }
        leaves.saveAll(created);
        return new BookView(book, a, Map.of(LeafStatus.AVAILABLE, count));
    }

    // ------------------------------------------------------------------------------------------ leaves

    @Transactional(readOnly = true)
    public Page<ChequeLeaf> leaves(UUID bookId, UUID bankAccountId, LeafStatus status, String q, Pageable pageable) {
        List<UUID> bookIds = bankAccountId == null ? null
                : books.findByBankAccountId(bankAccountId).stream().map(ChequeBook::getId).toList();
        Specification<ChequeLeaf> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (bookId != null) {
                p.add(cb.equal(root.get("bookId"), bookId));
            }
            if (bookIds != null) {
                p.add(bookIds.isEmpty() ? cb.disjunction() : root.get("bookId").in(bookIds));
            }
            if (status != null) {
                p.add(cb.equal(root.get("status"), status));
            }
            if (q != null && !q.isBlank()) {
                String like = "%" + q.strip().toLowerCase(Locale.ROOT) + "%";
                p.add(cb.or(cb.like(root.get("chequeNo"), like), cb.like(cb.lower(cb.coalesce(root.get("issuedTo"), "")), like)));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        return leaves.findAll(spec, pageable);
    }

    /** CHQ-03 / CHQ-04: issue an AVAILABLE leaf. A second issue of the same leaf fails with 409. */
    @Transactional
    public ChequeLeaf issue(UUID leafId, IssueCommand cmd) {
        if (cmd.purpose() == null) {
            throw ApiException.badRequest(ChequeErrors.ISSUE_INVALID, "Choose the purpose.");
        }
        if (cmd.purpose() == Purpose.INVESTMENT_SECURITY) {
            throw ApiException.badRequest(ChequeErrors.ISSUE_INVALID,
                    "Security cheques are issued from the investment, when it is activated.");
        }
        String to = trim(cmd.issuedTo());
        if (to == null) {
            throw ApiException.badRequest(ChequeErrors.ISSUE_INVALID, "Enter who the cheque is issued to.");
        }
        if (cmd.amount() != null && cmd.amount() <= 0) {
            throw ApiException.badRequest(ChequeErrors.ISSUE_INVALID, "The amount must be more than zero.");
        }
        doIssue(leafId, cmd.version(), cmd.purpose(), to, cmd.amount(), cmd.chequeDate(), cmd.maturityDate(), null,
                trim(cmd.remark()));
        return leaf(leafId);
    }

    /** CHQ-05: manual status change with a remark; only the moves in {@link LeafStatus#manualNext()}. */
    @Transactional
    public ChequeLeaf changeStatus(UUID leafId, LeafStatus to, String remark, Long version) {
        ChequeLeaf l = leaf(leafId);
        if (version != null && !version.equals(l.getVersion())) {
            throw new ApiException(HttpStatus.CONFLICT, ChequeErrors.LEAF_CHANGED,
                    "This cheque was changed by someone else. Reload and try again.");
        }
        if (to == null || !l.getStatus().manualNext().contains(to)) {
            throw new ApiException(HttpStatus.CONFLICT, ChequeErrors.STATUS_NOT_ALLOWED,
                    "A cheque that is " + label(l.getStatus()) + " cannot be marked " + label(to) + ".");
        }
        String r = trim(remark);
        if (r == null) {
            throw ApiException.badRequest(ChequeErrors.REMARK_REQUIRED, "Please write a remark.");
        }
        LeafStatus from = l.getStatus();
        l.changeStatus(to, r);
        // Owner, 8 Dec 2026: red = missing / not found in the record. Cleared when the leaf is found again.
        if (to == LeafStatus.NOT_PRESENT) {
            l.colour(LeafColour.RED);
        } else if (from == LeafStatus.NOT_PRESENT && l.getColour() == LeafColour.RED) {
            l.colour(null);
        }
        leaves.flush();
        event(leafId, "STATUS", from, to, r);
        return l;
    }

    @Transactional
    public ChequeLeaf colour(UUID leafId, LeafColour colour) {
        ChequeLeaf l = leaf(leafId);
        l.colour(colour);
        leaves.flush();
        event(leafId, "COLOUR", l.getStatus(), l.getStatus(), colour == null ? "none" : colour.name());
        return l;
    }

    @Transactional(readOnly = true)
    public ChequeLeaf leaf(UUID id) {
        return leaves.findById(id).orElseThrow(() -> ApiException.notFound(ChequeErrors.LEAF_NOT_FOUND, "Cheque not found."));
    }

    @Transactional(readOnly = true)
    public Map<UUID, ChequeBook> booksById() {
        return books.findAll().stream().collect(Collectors.toMap(ChequeBook::getId, Function.identity()));
    }

    @Transactional(readOnly = true)
    public Map<UUID, BankAccount> accountsById() {
        return accounts.findAll().stream().collect(Collectors.toMap(BankAccount::getId, Function.identity()));
    }

    // ------------------------------------------------------------------------------------------ ChequeFacade

    @Override
    @Transactional(readOnly = true)
    public Optional<ChequeRef> find(UUID leafId) {
        return leaves.findById(leafId).map(this::ref);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ChequeRef> available() {
        Map<UUID, ChequeBook> b = booksById();
        Map<UUID, BankAccount> a = accountsById();
        return leaves.findByStatusOrderByChequeNo(LeafStatus.AVAILABLE).stream()
                .filter(l -> a.get(b.get(l.getBookId()).getBankAccountId()).isActive())
                .map(l -> ref(l, b, a))
                .toList();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void issueSecurityCheque(UUID leafId, UUID investmentId, String issuedTo, long amount, LocalDate chequeDate,
            LocalDate maturityDate) {
        doIssue(leafId, null, Purpose.INVESTMENT_SECURITY, issuedTo, amount, chequeDate, maturityDate, investmentId,
                "Security cheque");
    }

    // ------------------------------------------------------------------------------------------ helpers

    private void doIssue(UUID leafId, Long expectedVersion, Purpose purpose, String issuedTo, Long amount,
            LocalDate chequeDate, LocalDate maturityDate, UUID investmentId, String remark) {
        ChequeLeaf before = leaf(leafId);
        long version = expectedVersion != null ? expectedVersion : before.getVersion();
        int updated = leaves.issue(leafId, version, purpose, issuedTo, amount, chequeDate, maturityDate, investmentId,
                remark, clock.instant(), CurrentActor.userId().orElse(null));
        if (updated == 0) {
            throw ApiException.conflict(ChequeErrors.CHEQUE_ALREADY_ISSUED, "Cheque " + before.getChequeNo()
                    + " is already issued or was changed by someone else. Reload and choose another cheque.");
        }
        Map<String, Object> after = new LinkedHashMap<>(before.auditSnapshot()); // before.refresh() below
        after.put("status", LeafStatus.ISSUED);
        after.put("purpose", purpose);
        after.put("issuedTo", issuedTo);
        after.put("amount", amount);
        after.put("chequeDate", chequeDate);
        after.put("maturityDate", maturityDate);
        after.put("investmentId", investmentId);
        after.put("remark", remark);
        Map<String, Object> beforeSnapshot = before.auditSnapshot();
        em.refresh(before); // the managed leaf now shows ISSUED; nothing else in the context is touched
        audit.record("ISSUE", "CHEQUE_LEAF", leafId, beforeSnapshot, after);
        event(leafId, "ISSUED", LeafStatus.AVAILABLE, LeafStatus.ISSUED, remark);
    }

    private void event(UUID leafId, String event, LeafStatus from, LeafStatus to, String remark) {
        jdbc.sql("""
                INSERT INTO cheque_event (id, leaf_id, event, from_status, to_status, remark, at, actor_id)
                VALUES (:id, :leaf, :event, :from, :to, :remark, :at, :actor)
                """)
                .param("id", UuidV7.next())
                .param("leaf", leafId)
                .param("event", event)
                .param("from", from == null ? null : from.name())
                .param("to", to == null ? null : to.name())
                .param("remark", remark)
                .param("at", java.sql.Timestamp.from(clock.instant()))
                .param("actor", CurrentActor.userId().orElse(null))
                .update();
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<in.bhairavi.app.cheque.SecurityChequeDetails> securityDetails(UUID leafId) {
        return leaves.findById(leafId).map(l -> {
            BankAccount a = accounts.findById(books.findById(l.getBookId()).orElseThrow().getBankAccountId()).orElseThrow();
            return new in.bhairavi.app.cheque.SecurityChequeDetails(a.getBank(), a.getBranch(),
                    a.getAccountNo(), l.getChequeNo(), l.getAmount(),
                    l.getChequeDate());
        });
    }

    @Override
    @Transactional
    public int importBook(String bank, String branch, String accountNo, String ifsc, String firstNo, String lastNo) {
        String number = PiiKind.BANK_ACCOUNT.normalise(accountNo);
        BankAccount account = accounts.findAllActiveRecords().stream().filter(a -> a.getAccountNo().equals(number))
                .findFirst().orElseGet(() -> createAccount(bank, branch, accountNo, ifsc));
        return Math.toIntExact(leaves.findByBookIdOrderByChequeNo(createBook(account.getId(), firstNo, lastNo).book().getId()).size());
    }

    @Override
    @Transactional(readOnly = true)
    public UUID availableLeaf(String chequeNo, String accountNo) {
        String wanted = chequeNo == null ? "" : chequeNo.strip().replaceFirst("^0+(?=\\d)", "");
        String number = accountNo == null || accountNo.isBlank() ? null : PiiKind.BANK_ACCOUNT.normalise(accountNo);
        Map<UUID, ChequeBook> b = booksById();
        Map<UUID, BankAccount> a = accountsById();
        List<ChequeLeaf> found = leaves.findByStatusOrderByChequeNo(LeafStatus.AVAILABLE).stream()
                .filter(l -> l.getChequeNo().replaceFirst("^0+(?=\\d)", "").equals(wanted))
                .filter(l -> number == null || a.get(b.get(l.getBookId()).getBankAccountId()).getAccountNo().equals(number))
                .toList();
        if (found.isEmpty()) {
            throw ApiException.badRequest("IMPORT_CHEQUE_NOT_FOUND", "Security cheque " + chequeNo
                    + " is not an unused cheque in the app. Add its cheque book (sheet \"Cheque books\") first.");
        }
        if (found.size() > 1) {
            throw ApiException.badRequest("IMPORT_CHEQUE_AMBIGUOUS", "Cheque number " + chequeNo
                    + " is in more than one cheque book. Fill in \"Cheque account number\" too.");
        }
        return found.get(0).getId();
    }

    private ChequeRef ref(ChequeLeaf l) {
        return ref(l, booksById(), accountsById());
    }

    private static ChequeRef ref(ChequeLeaf l, Map<UUID, ChequeBook> b, Map<UUID, BankAccount> a) {
        BankAccount account = a.get(b.get(l.getBookId()).getBankAccountId());
        return new ChequeRef(l.getId(), l.getChequeNo(), l.getStatus().name(), account.getId(), account.label());
    }

    private BankAccount account(UUID id) {
        return accounts.findById(id).filter(a -> a.getDeletedAt() == null)
                .orElseThrow(() -> ApiException.notFound(ChequeErrors.ACCOUNT_NOT_FOUND, "Bank account not found."));
    }

    private static String ifsc(String raw) {
        String i = raw == null ? "" : raw.strip().toUpperCase(Locale.ROOT);
        if (!IFSC.matcher(i).matches()) {
            throw ApiException.badRequest(ChequeErrors.IFSC_INVALID, "IFSC must look like SBIN0001234.");
        }
        return i;
    }

    private static String pad(BigInteger n, int width) {
        String s = n.toString();
        return s.length() >= width ? s : "0".repeat(width - s.length()) + s;
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    static String label(LeafStatus s) {
        return s == null ? "?" : s.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }
}
