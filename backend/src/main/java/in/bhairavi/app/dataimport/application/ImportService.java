package in.bhairavi.app.dataimport.application;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import in.bhairavi.app.audit.AuditFacade;
import in.bhairavi.app.cheque.ChequeFacade;
import in.bhairavi.app.investment.InvestmentFacade;
import in.bhairavi.app.investor.InvestorFacade;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.security.AuthUser;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Reads the filled template and imports cheque books, investors and investments, in that order, in ONE transaction:
 * "check" runs everything and then undoes it, so it finds exactly the problems the real import would hit; "import"
 * keeps it only if there was no problem at all (all or nothing).
 */
@Service
public class ImportService {

    public static final String IMPORT_FILE_INVALID = "IMPORT_FILE_INVALID";
    private static final Logger log = LoggerFactory.getLogger(ImportService.class);

    public record Problem(String sheet, int row, String message) {
    }

    public record Report(boolean saved, int chequeBooks, int cheques, int investors, int investments, int payouts,
            int payoutsMarkedPaid, List<Problem> problems) {
    }

    static final Map<String, String> TYPES = Map.of("monthly", "MONTHLY", "monthlyreturn", "MONTHLY", "moin", "MONTHLY",
            "fixed", "FIXED", "fixedterm", "FIXED", "ftin", "FIXED");
    static final Map<String, String> MODES = Map.ofEntries(Map.entry("cash", "CASH"), Map.entry("cheque", "CHEQUE"),
            Map.entry("chq", "CHEQUE"), Map.entry("upi", "UPI"), Map.entry("neft", "NEFT"), Map.entry("rtgs", "NEFT"),
            Map.entry("banktransfer", "NEFT"), Map.entry("phonepe", "PHONEPE"));
    static final Map<String, String> RATE_PER = Map.of("month", "PER_MONTH", "permonth", "PER_MONTH", "year", "PER_YEAR",
            "peryear", "PER_YEAR");
    static final Map<String, String> EVERY = Map.of("month", "MONTHLY", "monthly", "MONTHLY", "3months", "QUARTERLY",
            "quarter", "QUARTERLY", "quarterly", "QUARTERLY", "year", "YEARLY", "yearly", "YEARLY", "2years", "TWO_YEARLY");

    private final ChequeFacade cheques;
    private final InvestorFacade investors;
    private final InvestmentFacade investments;
    private final AuditFacade audit;
    private final TransactionTemplate tx;

    ImportService(ChequeFacade cheques, InvestorFacade investors, InvestmentFacade investments, AuditFacade audit,
            TransactionTemplate tx) {
        this.cheques = cheques;
        this.investors = investors;
        this.investments = investments;
        this.audit = audit;
        this.tx = tx;
    }

    public Report check(AuthUser actor, byte[] file) {
        return run(actor, file, false);
    }

    public Report importAll(AuthUser actor, byte[] file) {
        return run(actor, file, true);
    }

    private Report run(AuthUser actor, byte[] file, boolean keep) {
        Workbook wb = open(file);
        try (wb) {
            Report report = tx.execute(status -> {
                Report r = load(actor, wb);
                if (!keep || !r.problems().isEmpty()) {
                    status.setRollbackOnly();
                    return new Report(false, r.chequeBooks(), r.cheques(), r.investors(), r.investments(), r.payouts(),
                            r.payoutsMarkedPaid(), r.problems());
                }
                audit.record("IMPORT", "DATA_IMPORT", null, null, summary(r, file));
                return r;
            });
            if (report.saved()) {
                log.info("Import saved: {} books, {} investors, {} investments", report.chequeBooks(), report.investors(),
                        report.investments());
            }
            return report;
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static Workbook open(byte[] file) {
        try {
            return new XSSFWorkbook(new ByteArrayInputStream(file));
        } catch (IOException | RuntimeException e) {
            throw ApiException.badRequest(IMPORT_FILE_INVALID, "This is not an Excel (.xlsx) file. Please use the template.");
        }
    }

    private Report load(AuthUser actor, Workbook wb) {
        List<Problem> problems = new ArrayList<>();
        int books = 0, leaves = 0, people = 0, invs = 0, rows = 0, paid = 0;

        for (ExcelRow r : rows(wb, Sheets.BOOKS, Sheets.BOOK_COLS, problems)) {
            try {
                leaves += cheques.importBook(r.required("Bank"), r.optional("Branch"), r.required("Account number"),
                        r.required("IFSC"), r.required("First cheque no"), r.required("Last cheque no"));
                books++;
            } catch (ExcelRow.BadValue | ApiException e) {
                problems.add(new Problem(Sheets.BOOKS, r.number, e.getMessage()));
            }
        }

        Map<String, UUID> byMobile = new HashMap<>();
        for (ExcelRow r : rows(wb, Sheets.INVESTORS, Sheets.INVESTOR_COLS, problems)) {
            try {
                String mobile = r.required("Mobile");
                UUID id = investors.importInvestor(actor, new InvestorFacade.NewInvestor(r.required("Name (English)"),
                        r.optional("Name (Marathi)"), mobile, r.optional("Email"), r.optional("Address"),
                        r.date("Date of birth", false), r.date("Wedding anniversary", false), r.optional("Aadhaar"),
                        r.optional("PAN"), r.optional("Bank account"), r.optional("IFSC"), r.optional("UPI id")));
                byMobile.put(digits(mobile), id);
                people++;
            } catch (ExcelRow.BadValue | ApiException e) {
                problems.add(new Problem(Sheets.INVESTORS, r.number, e.getMessage()));
            }
        }

        for (ExcelRow r : rows(wb, Sheets.INVESTMENTS, Sheets.INVESTMENT_COLS, problems)) {
            try {
                String mobile = r.required("Investor mobile");
                UUID investor = byMobile.get(digits(mobile));
                if (investor == null) {
                    investor = investors.findByMobile(mobile).map(i -> i.id()).orElseThrow(() -> new ExcelRow.BadValue(
                            "No investor with mobile " + mobile + " (add them in the sheet \"Investors\")"));
                }
                String type = r.choice("Type", TYPES, true, null);
                UUID cheque = cheques.availableLeaf(r.required("Security cheque no"), r.optional("Cheque account number"));
                InvestmentFacade.Imported done = investments.importActive(actor, new InvestmentFacade.ImportedInvestment(
                        investor, r.required("Ref. No."), type, r.date("Investment date", true), r.rupees("Amount", true),
                        r.choice("Money received by", MODES, true, null), r.percent("Return rate %"),
                        "MONTHLY".equals(type) ? r.choice("Rate per", RATE_PER, false, "PER_MONTH") : null,
                        "MONTHLY".equals(type) ? r.choice("Paid every", EVERY, false, "MONTHLY") : null,
                        r.whole("Payout day"), r.date("First payout date", false), r.whole("Months"),
                        r.whole("Notice days"), r.rupees("Amount at maturity", false),
                        r.choice("Pay returns by", MODES, false, null), cheque, r.date("Returns paid up to", false)));
                invs++;
                rows += done.payouts();
                paid += done.markedPaid();
            } catch (ExcelRow.BadValue | ApiException e) {
                problems.add(new Problem(Sheets.INVESTMENTS, r.number, e.getMessage()));
            } catch (IllegalArgumentException e) {
                problems.add(new Problem(Sheets.INVESTMENTS, r.number, "A value is not one of the choices"));
            }
        }
        return new Report(true, books, leaves, people, invs, rows, paid, problems);
    }

    /** The data rows of a sheet (blank rows skipped). A missing sheet or column is a problem. */
    private static List<ExcelRow> rows(Workbook wb, String name, String[] columns, List<Problem> problems) {
        Sheet sheet = wb.getSheet(name);
        if (sheet == null) {
            problems.add(new Problem(name, 0, "The sheet \"" + name + "\" is missing. Use the template."));
            return List.of();
        }
        Row header = sheet.getRow(0);
        Map<String, Integer> index = new LinkedHashMap<>();
        if (header != null) {
            header.forEach(c -> index.put(Sheets.key(c.getStringCellValue()), c.getColumnIndex()));
        }
        for (String col : columns) {
            if (!index.containsKey(Sheets.key(col))) {
                problems.add(new Problem(name, 1, "The column \"" + col.replace(" *", "") + "\" is missing. Use the template."));
                return List.of();
            }
        }
        List<ExcelRow> out = new ArrayList<>();
        for (int i = 1; i <= sheet.getLastRowNum(); i++) {
            Row row = sheet.getRow(i);
            if (row != null) {
                ExcelRow r = new ExcelRow(row, index);
                if (!r.blank()) {
                    out.add(r);
                }
            }
        }
        return out;
    }

    private static String digits(String mobile) {
        String d = mobile.replaceAll("\\D", "");
        return d.length() > 10 ? d.substring(d.length() - 10) : d;
    }

    private static Map<String, Object> summary(Report r, byte[] file) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("chequeBooks", r.chequeBooks());
        m.put("investors", r.investors());
        m.put("investments", r.investments());
        m.put("payouts", r.payouts());
        m.put("payoutsMarkedPaid", r.payoutsMarkedPaid());
        try {
            m.put("fileSha256", HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(file)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        return m;
    }
}
