package in.bhairavi.app.identity.application;

import java.util.Optional;
import java.util.regex.Pattern;

/** Indian mobile numbers, stored as 10 digits. Accepts spaces, dashes and a +91 / 91 / 0 prefix. */
final class Mobiles {

    private static final Pattern TEN_DIGITS = Pattern.compile("[6-9]\\d{9}");

    private Mobiles() {
    }

    static Optional<String> normalize(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String digits = raw.replaceAll("[\\s()-]", "");
        if (digits.startsWith("+91")) {
            digits = digits.substring(3);
        } else if (digits.length() == 12 && digits.startsWith("91")) {
            digits = digits.substring(2);
        } else if (digits.length() == 11 && digits.startsWith("0")) {
            digits = digits.substring(1);
        }
        return TEN_DIGITS.matcher(digits).matches() ? Optional.of(digits) : Optional.empty();
    }

    static boolean looksLikeEmail(String login) {
        return login != null && login.contains("@");
    }
}
