package in.bhairavi.app.investment.application;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import in.bhairavi.app.audit.AuditFacade;
import in.bhairavi.app.cheque.ChequeFacade;
import in.bhairavi.app.cheque.SecurityChequeDetails;
import in.bhairavi.app.files.FilesFacade;
import in.bhairavi.app.investment.domain.Frequency;
import in.bhairavi.app.investment.domain.Investment;
import in.bhairavi.app.investment.domain.InvestmentType;
import in.bhairavi.app.investment.domain.PaymentMode;
import in.bhairavi.app.investment.domain.RateBasis;
import in.bhairavi.app.investment.domain.TenureType;
import in.bhairavi.app.investor.InvestorFacade;
import in.bhairavi.app.investor.InvestorNoteDetails;
import in.bhairavi.app.settings.FirmProfile;
import in.bhairavi.app.settings.SettingsFacade;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.pdf.PdfRenderer;
import in.bhairavi.app.shared.security.AuthUser;
import in.bhairavi.app.shared.words.AmountInWords;
import in.bhairavi.app.shared.words.MarathiDigits;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

/**
 * The investment note (INVT-06, 07): the client's A4 format with the English header and details, Marathi clauses from
 * the editable wording, amounts in words, English or Marathi digits, masked Aadhaar, and the stored logo, stamp and
 * signature. It is also the receipt. Saved once (with SHA-256) and served unchanged afterwards; a correction is a new
 * version with a reason. Every save and download is in the activity log.
 */
@Service
public class InvestmentNoteService {

    public static final String NOTE_NOT_READY = "NOTE_NOT_READY";
    public static final String NOTE_REASON_REQUIRED = "NOTE_REASON_REQUIRED";
    static final String DOC_PREFIX = "NOTE_";
    private static final org.slf4j.Logger log = org.slf4j.LoggerFactory.getLogger(InvestmentNoteService.class);
    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** INVT-06: digits in the Marathi text (and the cheque number), chosen per note; English by default. */
    public enum Digits { ENGLISH, MARATHI }

    private final InvestmentService investments;
    private final InvestorFacade investors;
    private final ChequeFacade cheques;
    private final SettingsFacade settings;
    private final FilesFacade files;
    private final NoteTemplates templates;
    private final TemplateEngine thymeleaf;
    private final PdfRenderer pdf;
    private final AuditFacade audit;
    private final in.bhairavi.app.investment.infra.InvestmentRepository investmentsRepository;

    InvestmentNoteService(InvestmentService investments, InvestorFacade investors, ChequeFacade cheques,
            SettingsFacade settings, FilesFacade files, NoteTemplates templates, TemplateEngine thymeleaf,
            PdfRenderer pdf, AuditFacade audit, in.bhairavi.app.investment.infra.InvestmentRepository investmentsRepository) {
        this.investmentsRepository = investmentsRepository;
        this.investments = investments;
        this.investors = investors;
        this.cheques = cheques;
        this.settings = settings;
        this.files = files;
        this.templates = templates;
        this.thymeleaf = thymeleaf;
        this.pdf = pdf;
        this.audit = audit;
    }

    /** A saved copy of the note: which digits, its version, when it was made and its SHA-256. */
    public record SavedNote(UUID fileId, Digits digits, int version, java.time.Instant createdAt, String sha256) {
    }

    /**
     * The note of an active investment the user may see (owner, 14 Dec 2026): the copy saved when it was first made
     * after approval, never re-made from changed wording or settings. English digits are saved right after approval;
     * the Marathi-digit copy is saved the first time someone asks for it. Every download is logged.
     */
    @Transactional
    public byte[] pdf(AuthUser actor, UUID investmentId, Digits digits) {
        Investment i = investments.get(actor, investmentId);
        if (i.getRefNo() == null) {
            throw ApiException.conflict(NOTE_NOT_READY, "The note is ready after the investment is approved.");
        }
        SavedNote copy = latest(i.getId(), digits).orElseGet(() -> save(i, digits, null));
        byte[] out = files.content(copy.fileId()).orElseThrow();
        audit.record("NOTE_PDF", InvestmentService.ENTITY_TYPE, i.getId(), null,
                Map.of("refNo", i.getRefNo(), "digits", digits.name(), "version", copy.version()));
        return out;
    }

    /** Saved copies, newest version first per digits. */
    @Transactional(readOnly = true)
    public List<SavedNote> saved(AuthUser actor, UUID investmentId) {
        Investment i = investments.get(actor, investmentId);
        return files.listFor(InvestmentService.ENTITY_TYPE, i.getId()).stream()
                .filter(f -> f.docType() != null && f.docType().startsWith(DOC_PREFIX))
                .map(f -> new SavedNote(f.id(), Digits.valueOf(f.docType().substring(DOC_PREFIX.length())),
                        f.docVersion(), f.createdAt(), f.sha256()))
                .sorted(java.util.Comparator.comparing(SavedNote::digits).thenComparing(SavedNote::version,
                        java.util.Comparator.reverseOrder()))
                .toList();
    }

    /**
     * Correction after approval (Admin, with a reason): a new version of each saved copy is made from today's data;
     * the old versions are kept and the reason goes to the activity log.
     */
    @Transactional
    public List<SavedNote> remake(AuthUser actor, UUID investmentId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw ApiException.badRequest(NOTE_REASON_REQUIRED, "Please write why the note is being made again.");
        }
        Investment i = investments.get(actor, investmentId);
        if (i.getRefNo() == null) {
            throw ApiException.conflict(NOTE_NOT_READY, "The note is ready after the investment is approved.");
        }
        java.util.Set<Digits> kinds = new java.util.TreeSet<>(Set.of(Digits.ENGLISH));
        saved(actor, investmentId).forEach(n -> kinds.add(n.digits()));
        List<SavedNote> made = new ArrayList<>();
        for (Digits d : kinds) {
            made.add(save(i, d, reason.strip()));
        }
        return made;
    }

    /** After approval is saved: keep the English-digit copy. If the PDF service is down, the first download makes it. */
    @org.springframework.transaction.event.TransactionalEventListener
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    void on(InvestmentService.Activated e) {
        try {
            Investment i = investmentsRepository.findById(e.investmentId()).orElseThrow();
            if (latest(i.getId(), Digits.ENGLISH).isEmpty()) {
                save(i, Digits.ENGLISH, null);
            }
        } catch (RuntimeException ex) {
            log.warn("Could not save the note of investment {} now; it will be made on first download: {}",
                    e.investmentId(), ex.getMessage());
        }
    }

    private java.util.Optional<SavedNote> latest(UUID investmentId, Digits digits) {
        String doc = DOC_PREFIX + digits.name();
        return files.listFor(InvestmentService.ENTITY_TYPE, investmentId).stream()
                .filter(f -> doc.equals(f.docType()))
                .max(java.util.Comparator.comparingInt(in.bhairavi.app.files.FileInfo::docVersion))
                .map(f -> new SavedNote(f.id(), digits, f.docVersion(), f.createdAt(), f.sha256()));
    }

    private SavedNote save(Investment i, Digits digits, String reason) {
        byte[] bytes = pdf.a4(html(i, digits));
        String name = fileName(i).replace(".pdf", digits == Digits.MARATHI ? "-MR.pdf" : ".pdf");
        in.bhairavi.app.files.FileInfo f = files.storeFor(bytes, name, InvestmentService.ENTITY_TYPE, i.getId(),
                DOC_PREFIX + digits.name());
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("refNo", i.getRefNo());
        after.put("digits", digits.name());
        after.put("version", f.docVersion());
        after.put("sha256", f.sha256());
        if (reason != null) {
            after.put("reason", reason);
        }
        audit.record(reason == null ? "NOTE_SAVED" : "NOTE_REMADE", InvestmentService.ENTITY_TYPE, i.getId(), null, after);
        return new SavedNote(f.id(), digits, f.docVersion(), f.createdAt(), f.sha256());
    }

    /** File name for the download, e.g. "Note-MOIN001-2027.pdf". */
    public static String fileName(Investment i) {
        return "Note-" + (i.getRefNo() == null ? "draft" : i.getRefNo().replace('/', '-')) + ".pdf";
    }

    // ------------------------------------------------------------------------------------------ HTML

    @Transactional(readOnly = true)
    public String html(Investment i, Digits digits) {
        if (i.getRefNo() == null) {
            throw ApiException.conflict(NOTE_NOT_READY, "The note is ready after the investment is approved.");
        }
        boolean mr = digits == Digits.MARATHI;
        InvestorNoteDetails who = investors.noteDetails(i.getInvestorId())
                .orElseGet(() -> new InvestorNoteDetails("", null, null, null));
        SecurityChequeDetails cheque = i.getSecurityChequeId() == null ? null
                : cheques.securityDetails(i.getSecurityChequeId()).orElse(null);
        FirmProfile firm = settings.firm();
        Map<String, String> words = templates.bodies();
        Map<String, String> v = values(i, who);

        List<String> clauses = new ArrayList<>();
        clauses.add(NoteTemplates.fill(words.get("INVEST_LINE"), v));
        if (i.getType() == InvestmentType.FIXED) {
            clauses.add(NoteTemplates.fill(words.get("FIXED_PERIOD"), v));
            clauses.add(NoteTemplates.fill(words.get("FIXED_RETURN"), v));
        } else {
            clauses.add(NoteTemplates.fill(words.get("MONTHLY_RETURN"), v));
            clauses.add(NoteTemplates.fill(words.get(i.getTenureType() == TenureType.FIXED_MONTHS
                    ? "MONTHLY_PERIOD_FIXED" : "MONTHLY_PERIOD_OPEN"), v));
            clauses.add(NoteTemplates.fill(words.get("MONTHLY_PAYMENT"), v));
        }
        if (mr) {
            clauses.replaceAll(MarathiDigits::of);
        }

        Context ctx = new Context();
        ctx.setVariable("firmName", blank(firm.name()) ? "BHAIRAVI INVESTOR'S" : firm.name());
        ctx.setVariable("tagline", words.get("TAGLINE"));
        ctx.setVariable("address", firm.address());
        ctx.setVariable("proprietor", firm.proprietorName());
        ctx.setVariable("proprietorMobile", blank(firm.proprietorMobile()) ? firm.phone() : firm.proprietorMobile());
        ctx.setVariable("footer", words.get("FOOTER"));
        ctx.setVariable("logo", image(firm.logoFileId(), "note/logo.png"));
        ctx.setVariable("stamp", image(firm.stampFileId(), null));
        ctx.setVariable("signature", image(firm.signatureFileId(), null));
        ctx.setVariable("refNo", i.getRefNo());
        ctx.setVariable("date", DMY.format(i.getInvestDate()));
        ctx.setVariable("investorName", who.nameEn().toUpperCase(java.util.Locale.ROOT));
        ctx.setVariable("investorAddress", who.address());
        ctx.setVariable("aadhaar", who.aadhaarMasked());
        ctx.setVariable("mode", modeEn(i.getMode()));
        ctx.setVariable("amount", rupees(i.getAmount()) + "/-(" + wordsEn(i.getAmount()) + ")");
        if (cheque != null) {
            ctx.setVariable("chequeBank", cheque.bank());
            ctx.setVariable("chequeBranch", cheque.branch());
            ctx.setVariable("chequeAccount", cheque.accountNo());
            ctx.setVariable("chequeNo", mr ? MarathiDigits.of(cheque.chequeNo()) : cheque.chequeNo());
            ctx.setVariable("chequeAmount", cheque.amount() == null ? "" : rupees(cheque.amount()) + "/-");
            ctx.setVariable("chequeDate", cheque.chequeDate() == null ? "BLANK" : DMY.format(cheque.chequeDate()));
        }
        ctx.setVariable("clauses", clauses);
        ctx.setVariable("signTaker", words.get("SIGN_TAKER"));
        ctx.setVariable("signGiver", words.get("SIGN_GIVER"));
        ctx.setVariable("takerName", blank(who.nameMr()) ? who.nameEn() : who.nameMr());
        ctx.setVariable("giverName", blank(firm.proprietorNameMr()) ? firm.proprietorName() : firm.proprietorNameMr());
        return thymeleaf.process("note/investment-note", ctx);
    }

    /** Placeholder values for the Marathi wording. Numbers use English digits here; Marathi digits come after. */
    static Map<String, String> values(Investment i, InvestorNoteDetails who) {
        Map<String, String> v = new LinkedHashMap<>();
        v.put("investDate", DMY.format(i.getInvestDate()));
        v.put("investorMr", blank(who.nameMr()) ? who.nameEn() : who.nameMr());
        v.put("amount", rupees(i.getAmount()));
        v.put("amountWordsMr", AmountInWords.marathi(i.getAmount()));
        v.put("amountShortMr", shortMr(i.getAmount()));
        if (i.getType() == InvestmentType.FIXED) {
            long maturity = i.getMaturityAmount() == null ? 0 : i.getMaturityAmount();
            long profit = Math.max(0, maturity - i.getAmount());
            v.put("tenureMr", tenureMr(i.getTenureMonths()));
            v.put("profit", rupees(profit));
            v.put("profitShortMr", shortMr(profit));
            v.put("maturity", rupees(maturity));
            v.put("maturityShortMr", shortMr(maturity));
            v.put("maturityDate", i.getMaturityDate() == null ? "" : DMY.format(i.getMaturityDate()));
        } else {
            long payout = i.getPayoutAmount() == null ? 0 : i.getPayoutAmount();
            v.put("periodMr", periodMr(i.getFrequency()));
            v.put("rateMr", rateMr(i.getRateBp(), i.getRateBasis()));
            v.put("rate", percent(i.getRateBp()));
            v.put("payout", rupees(payout));
            v.put("payoutWordsMr", AmountInWords.marathi(payout));
            v.put("payoutShortMr", shortMr(payout));
            v.put("payoutDay2", i.getPayoutDay() == null ? "" : String.format("%02d", i.getPayoutDay()));
            v.put("noticeMr", noticeMr(i.getNoticeDays()));
            v.put("tenureMr", tenureMr(i.getTenureMonths()));
            v.put("maturityDate", i.getMaturityDate() == null ? "" : DMY.format(i.getMaturityDate()));
            v.put("payoutDay", i.getPayoutDay() == null ? "" : String.valueOf(i.getPayoutDay()));
            v.put("scheduleMr", scheduleMr(i.getFrequency(), i.getPayoutDay()));
            v.put("payoutModeMr", modeMr(i.getPayoutMode()));
        }
        return v;
    }

    // ------------------------------------------------------------------------------------------ words

    /** 50000000 → "500000"; with paise "500000.50" (the samples print "500000/-"). */
    static String rupees(long paise) {
        return paise % 100 == 0 ? String.valueOf(paise / 100) : String.format("%d.%02d", paise / 100, paise % 100);
    }

    /** Decision C: the sample's style, "Five Lac Rs Only". */
    static String wordsEn(long paise) {
        return AmountInWords.english(paise).replace("Lakh", "Lac").replace("Rupees", "Rs").replace("Rupee", "Rs");
    }

    /** "पाच लाख" (without "रुपये मात्र"), as in "(पाच लाख मुद्दल)". */
    static String shortMr(long paise) {
        return AmountInWords.marathi(paise).replace(" रुपये मात्र", "").replace(" रुपया मात्र", "");
    }

    static String percent(Integer bp) {
        if (bp == null) {
            return "";
        }
        return java.math.BigDecimal.valueOf(bp, 2).stripTrailingZeros().toPlainString();
    }

    static String rateMr(Integer bp, RateBasis basis) {
        return (basis == RateBasis.PER_YEAR ? "वार्षिक " : "दरमहा ") + percent(bp) + "%";
    }

    static String periodMr(Frequency f) {
        if (f == null) {
            return "";
        }
        return switch (f) {
            case MONTHLY -> "मासिक";
            case QUARTERLY -> "त्रैमासिक";
            case YEARLY -> "वार्षिक";
            case TWO_YEARLY -> "दर दोन वर्षांचा";
            case CUSTOM -> "ठरलेल्या कालावधीचा";
        };
    }

    static String scheduleMr(Frequency f, Integer day) {
        String d = day == null ? "" : " " + day + " तारखेला";
        if (f == null) {
            return d.strip();
        }
        return switch (f) {
            case MONTHLY -> "दर महिन्याच्या" + d;
            case QUARTERLY -> "दर तीन महिन्यांनी" + d;
            case YEARLY -> "दरवर्षी" + d;
            case TWO_YEARLY -> "दर दोन वर्षांनी" + d;
            case CUSTOM -> "ठरलेल्या दिवशी";
        };
    }

    static String noticeMr(Integer days) {
        if (days == null || days <= 0) {
            return "";
        }
        return switch (days) {
            case 7 -> "सात दिवस";
            case 15 -> "पंधरा दिवस";
            case 30 -> "एक महिना";
            case 60 -> "दोन महिने";
            case 90 -> "तीन महिने";
            default -> days + " दिवस";
        };
    }

    /** 42 → "साडेतीन वर्षे (42 महिने)", as on the fixed-term sample. */
    static String tenureMr(Integer months) {
        if (months == null || months <= 0) {
            return "";
        }
        String years = switch (months) {
            case 6 -> "सहा महिने";
            case 12 -> "एक वर्ष";
            case 18 -> "दीड वर्ष";
            case 24 -> "दोन वर्षे";
            case 30 -> "अडीच वर्षे";
            case 36 -> "तीन वर्षे";
            case 42 -> "साडेतीन वर्षे";
            case 48 -> "चार वर्षे";
            case 54 -> "साडेचार वर्षे";
            case 60 -> "पाच वर्षे";
            default -> null;
        };
        return years == null ? months + " महिने" : months == 6 ? years : years + " (" + months + " महिने)";
    }

    /** How the return is sent, as in "… रोजी फोन पे वर पाठविण्यात येईल" (signed monthly sample). */
    static String modeMr(PaymentMode m) {
        if (m == null) {
            return "";
        }
        return switch (m) {
            case PHONEPE -> "फोन पे वर";
            case UPI -> "UPI वर";
            case NEFT -> "बँक ट्रान्सफर (NEFT) ने";
            case CASH -> "रोख स्वरूपात";
            case CHEQUE -> "चेकने";
        };
    }

    /** As on the samples: "CASH", "CHQ". */
    static String modeEn(PaymentMode m) {
        if (m == null) {
            return "";
        }
        return switch (m) {
            case CASH -> "CASH";
            case CHEQUE -> "CHQ";
            case NEFT -> "NEFT";
            case UPI -> "UPI";
            case PHONEPE -> "PhonePe";
        };
    }

    // ------------------------------------------------------------------------------------------ images

    /** A data URI of the stored image, or of the built-in file, or null. */
    private String image(UUID fileId, String fallback) {
        if (fileId != null) {
            var bytes = files.content(fileId);
            var info = files.find(fileId);
            if (bytes.isPresent() && info.isPresent()) {
                return "data:" + info.get().mime() + ";base64," + Base64.getEncoder().encodeToString(bytes.get());
            }
        }
        if (fallback == null) {
            return null;
        }
        try (InputStream in = new ClassPathResource(fallback).getInputStream()) {
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(in.readAllBytes());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
