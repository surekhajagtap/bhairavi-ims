package in.bhairavi.app.shared.pii;

import java.util.Locale;

/**
 * Kinds of personal data with their normal form (used before hashing and storing) and mask (NFR-04).
 * Normalising only strips spaces/dashes and fixes case; format validation belongs to the module that accepts input.
 */
public enum PiiKind {

    /** 12 digits; masked as {@code XXXX XXXX 8020} (INVR-05). */
    AADHAAR {
        @Override
        String clean(String v) {
            return digitsOnly(v);
        }

        @Override
        String maskClean(String v) {
            return "XXXX XXXX " + last(v, 4);
        }
    },
    /** 10 characters, upper case; masked as {@code XXXXXX234F}. */
    PAN {
        @Override
        String clean(String v) {
            return v.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        }

        @Override
        String maskClean(String v) {
            return "X".repeat(Math.max(0, v.length() - 4)) + last(v, 4);
        }
    },
    /** Bank account number without spaces/dashes, upper case; masked as {@code XXXXXX1234}. */
    BANK_ACCOUNT {
        @Override
        String clean(String v) {
            return v.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        }

        @Override
        String maskClean(String v) {
            return "X".repeat(Math.max(0, v.length() - 4)) + last(v, 4);
        }
    },
    /** Indian mobile: last 10 digits, so "+91 98000 00001" and "9800000001" match. Not masked in the UI. */
    MOBILE {
        @Override
        String clean(String v) {
            String d = digitsOnly(v);
            return d.length() > 10 ? d.substring(d.length() - 10) : d;
        }

        @Override
        String maskClean(String v) {
            return "XXXXXX" + last(v, 4);
        }
    };

    abstract String clean(String value);

    abstract String maskClean(String cleanValue);

    /** Normal form, or {@code null} for null/blank input. */
    public String normalise(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String c = clean(value.strip());
        return c.isEmpty() ? null : c;
    }

    /** Masked form for screens, PDFs and logs; {@code null} for null/blank input. */
    public String mask(String value) {
        String c = normalise(value);
        return c == null ? null : maskClean(c);
    }

    private static String digitsOnly(String v) {
        return v.replaceAll("\\D", "");
    }

    private static String last(String v, int n) {
        return v.length() <= n ? v : v.substring(v.length() - n);
    }
}
