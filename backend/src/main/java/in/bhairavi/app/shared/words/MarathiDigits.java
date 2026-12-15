package in.bhairavi.app.shared.words;

/** Devanagari digits for Marathi text (INVT-06): 0–9 ↔ ०–९; everything else is left as it is. */
public final class MarathiDigits {

    private static final char MR_ZERO = '०'; // ०

    private MarathiDigits() {
    }

    public static String of(String text) {
        if (text == null) {
            return null;
        }
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            out.append(c >= '0' && c <= '9' ? (char) (MR_ZERO + (c - '0')) : c);
        }
        return out.toString();
    }

    public static String toEnglish(String text) {
        if (text == null) {
            return null;
        }
        StringBuilder out = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            out.append(c >= MR_ZERO && c <= MR_ZERO + 9 ? (char) ('0' + (c - MR_ZERO)) : c);
        }
        return out.toString();
    }
}
