package in.bhairavi.app.shared.text;

import java.text.MessageFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.ResourceBundle;

/**
 * Words shown to staff in alerts and emails, kept in {@code i18n/alerts.properties} so a Marathi file
 * ({@code alerts_mr.properties}) can be added later without code changes. Placeholders use {@link MessageFormat}
 * ({0}, {1}, …); an apostrophe in the file is written twice ('').
 */
public final class Texts {

    private static final Locale EN = Locale.ENGLISH;
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", EN);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", EN);

    private Texts() {
    }

    public static String get(String key, Object... args) {
        String pattern = ResourceBundle.getBundle("i18n/alerts", EN).getString(key);
        return args.length == 0 ? pattern.replace("''", "'") : new MessageFormat(pattern, EN).format(args);
    }

    /** Count-based choice: key + ".one" for 1, else key + ".many" with the count as {0}. */
    public static String count(String key, int n, Object... args) {
        Object[] all = new Object[args.length + 1];
        all[0] = n;
        System.arraycopy(args, 0, all, 1, args.length);
        return get(key + (n == 1 ? ".one" : ".many"), all);
    }

    /** Date and time the way people say it: "Saturday, 9 Jan 2027, 10:30 am" (IST wall-clock time). */
    public static String dayTime(java.time.LocalDateTime t) {
        return DAY.format(t) + ", " + TIME.format(t).toLowerCase(EN);
    }

    /** A business date the way people say it: "Saturday, 9 Jan 2027". */
    public static String day(LocalDate date) {
        return DAY.format(date);
    }
}
