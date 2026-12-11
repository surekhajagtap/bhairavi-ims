package in.bhairavi.app.notification;

import java.util.List;

/**
 * What an alert says, in plain words for office staff: a short title (bell, phone pop-up, email subject), one or two
 * sentences, then one line per item (investor, amount) and an optional total. The email shows the same content with a
 * greeting, a big "Open in app" button and a sign-off.
 *
 * @param link web path that opens the item, e.g. "/investments/{id}"
 */
public record Alert(String title, String message, List<Line> lines, Long totalPaise, String link) {

    public Alert {
        lines = lines == null ? List.of() : List.copyOf(lines);
    }

    public static Alert of(String title, String message, String link) {
        return new Alert(title, message, List.of(), null, link);
    }

    /**
     * One item: who (investor name and customer no.), a small detail under it (e.g. "Note No. MOIN001/2027"), an
     * amount in paise (or null) and a link that opens it (or null).
     */
    public record Line(String who, String detail, Long amountPaise, String link) {
    }
}
