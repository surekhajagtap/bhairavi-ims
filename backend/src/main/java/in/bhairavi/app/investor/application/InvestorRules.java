package in.bhairavi.app.investor.application;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import in.bhairavi.app.investor.domain.Nominee;
import in.bhairavi.app.shared.error.ApiException;
import in.bhairavi.app.shared.pii.PiiKind;

/** Normalising and format checks for investor fields. Each failure has its own error code. */
final class InvestorRules {

    private static final Pattern MOBILE = Pattern.compile("[6-9]\\d{9}");
    private static final Pattern AADHAAR = Pattern.compile("\\d{12}");
    private static final Pattern PAN = Pattern.compile("[A-Z]{5}\\d{4}[A-Z]");
    private static final Pattern BANK_ACCOUNT = Pattern.compile("\\d{9,18}");
    private static final Pattern IFSC = Pattern.compile("[A-Z]{4}0[A-Z0-9]{6}");
    /** Devanagari letters, signs and digits, joiners used in Marathi, spaces and . ' - (owner, 7 Dec 2026). */
    private static final Pattern MARATHI = Pattern.compile("[\\u0900-\\u097F\\u200C\\u200D .'-]+");
    private static final Pattern UPI = Pattern.compile("[A-Za-z0-9._-]{2,256}@[A-Za-z]{2,64}");
    static final int MAX_NOMINEES = 10;

    private InvestorRules() {
    }

    static String mobile(String raw) {
        String m = PiiKind.MOBILE.normalise(raw);
        if (m == null || !MOBILE.matcher(m).matches()) {
            throw ApiException.badRequest(InvestorErrors.MOBILE_INVALID, "Enter a 10-digit Indian mobile number.");
        }
        return m;
    }

    /** Optional mobile (nominee). */
    static String optionalMobile(String raw) {
        return blank(raw) ? null : mobile(raw);
    }

    /** The Marathi name is printed on the note, so it must be written in Marathi (Devanagari), not English letters. */
    static String nameMr(String raw) {
        if (blank(raw)) {
            return null;
        }
        String n = raw.strip().replaceAll("\\s+", " ");
        if (!MARATHI.matcher(n).matches() || !n.codePoints().anyMatch(c -> c >= 0x0900 && c <= 0x097F)) {
            throw ApiException.badRequest(InvestorErrors.NAME_MR_INVALID,
                    "Type the Marathi name in Marathi letters, e.g. सुरेखा जगताप.");
        }
        return n;
    }

    static String aadhaar(String raw) {
        String a = PiiKind.AADHAAR.normalise(raw);
        if (a == null) {
            return null;
        }
        if (!AADHAAR.matcher(a).matches() || !raw.replaceAll("[\\s-]", "").chars().allMatch(Character::isDigit)) {
            throw ApiException.badRequest(InvestorErrors.AADHAAR_INVALID, "Aadhaar must be 12 digits.");
        }
        return a;
    }

    static String pan(String raw) {
        String p = PiiKind.PAN.normalise(raw);
        if (p == null) {
            return null;
        }
        if (!PAN.matcher(p).matches()) {
            throw ApiException.badRequest(InvestorErrors.PAN_INVALID, "PAN must look like ABCDE1234F.");
        }
        return p;
    }

    static String bankAccount(String raw) {
        String b = PiiKind.BANK_ACCOUNT.normalise(raw);
        if (b == null) {
            return null;
        }
        if (!BANK_ACCOUNT.matcher(b).matches()) {
            throw ApiException.badRequest(InvestorErrors.BANK_ACCOUNT_INVALID,
                    "Bank account number must be 9 to 18 digits.");
        }
        return b;
    }

    static String ifsc(String raw) {
        if (blank(raw)) {
            return null;
        }
        String i = raw.strip().toUpperCase(Locale.ROOT);
        if (!IFSC.matcher(i).matches()) {
            throw ApiException.badRequest(InvestorErrors.IFSC_INVALID, "IFSC must look like SBIN0001234.");
        }
        return i;
    }

    static void bankDetailsTogether(String bankAccount, String ifsc) {
        if ((bankAccount == null) != (ifsc == null)) {
            throw ApiException.badRequest(InvestorErrors.BANK_DETAILS_INCOMPLETE,
                    "Enter both the bank account number and the IFSC, or neither.");
        }
    }

    static String upi(String raw) {
        if (blank(raw)) {
            return null;
        }
        String u = raw.strip();
        if (!UPI.matcher(u).matches()) {
            throw ApiException.badRequest(InvestorErrors.UPI_INVALID, "UPI id must look like name@bank.");
        }
        return u;
    }

    /** Each nominee needs a name, a relation and a share of 1–100 %; shares together make 100 %. */
    static List<Nominee> nominees(List<Nominee> raw) {
        if (raw == null || raw.isEmpty()) {
            return List.of();
        }
        if (raw.size() > MAX_NOMINEES) {
            throw ApiException.badRequest(InvestorErrors.NOMINEE_INVALID, "At most " + MAX_NOMINEES + " nominees.");
        }
        int total = 0;
        List<Nominee> out = new java.util.ArrayList<>();
        for (Nominee n : raw) {
            if (n == null || blank(n.name()) || blank(n.relation()) || n.name().strip().length() > 160
                    || n.relation().strip().length() > 60) {
                throw ApiException.badRequest(InvestorErrors.NOMINEE_INVALID,
                        "Each nominee needs a name and a relation.");
            }
            if (n.sharePercent() < 1 || n.sharePercent() > 100) {
                throw ApiException.badRequest(InvestorErrors.NOMINEE_INVALID,
                        "Each nominee's share must be between 1 and 100 %.");
            }
            total += n.sharePercent();
            out.add(new Nominee(n.name().strip(), n.relation().strip(), optionalMobile(n.mobile()), n.sharePercent()));
        }
        if (total != 100) {
            throw ApiException.badRequest(InvestorErrors.NOMINEE_INVALID, "Nominee shares must add up to 100 %.");
        }
        return List.copyOf(out);
    }

    static String trimToNull(String raw) {
        return blank(raw) ? null : raw.strip();
    }

    static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
