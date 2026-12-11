package in.bhairavi.app.notification.application;

import in.bhairavi.app.notification.Alert;
import in.bhairavi.app.shared.money.Money;
import in.bhairavi.app.shared.text.Texts;

/**
 * Turns an alert into plain text (phone pop-up, bell fallback) and into a simple, friendly email: greeting with the
 * first name, the message, one item per line with the amount, the total, one big "Open in app" button and a
 * sign-off. Words come from {@code i18n/alerts.properties}.
 */
final class AlertText {

    record Email(String subject, String text, String html) {
    }

    private AlertText() {
    }

    /** The whole alert as plain lines, one item per line. */
    static String plain(Alert a) {
        StringBuilder s = new StringBuilder();
        if (a.message() != null) {
            s.append(a.message());
        }
        for (Alert.Line l : a.lines()) {
            s.append(s.isEmpty() ? "" : "\n").append("• ").append(l.who());
            if (l.amountPaise() != null) {
                s.append(" – ").append(Money.formatIndian(l.amountPaise()));
            }
            if (l.detail() != null) {
                s.append(" (").append(l.detail()).append(')');
            }
        }
        if (a.totalPaise() != null && a.lines().size() > 1) {
            s.append("\n").append(Texts.get("email.total")).append(": ").append(Money.formatIndian(a.totalPaise()));
        }
        return s.isEmpty() ? null : s.toString();
    }

    static Email email(Alert a, String fullName, String firmName, String baseUrl) {
        String firm = firmName == null || firmName.isBlank() ? Texts.get("firm.default") : firmName.strip();
        String hello = Texts.get("email.greeting", firstName(fullName));
        String button = Texts.get("email.button");
        String url = url(baseUrl, a.link());
        String subject = Texts.get("email.subject.prefix") + " " + a.title();

        // Plain-text part
        StringBuilder t = new StringBuilder(hello).append("\n\n");
        if (a.message() != null) {
            t.append(a.message()).append("\n");
        }
        if (!a.lines().isEmpty()) {
            t.append("\n");
            for (Alert.Line l : a.lines()) {
                t.append("• ").append(l.who());
                if (l.amountPaise() != null) {
                    t.append(" – ").append(Money.formatIndian(l.amountPaise()));
                }
                t.append("\n");
                if (l.detail() != null) {
                    t.append("  ").append(l.detail()).append("\n");
                }
            }
            if (a.totalPaise() != null && a.lines().size() > 1) {
                t.append("\n").append(Texts.get("email.total")).append(": ").append(Money.formatIndian(a.totalPaise()))
                        .append("\n");
            }
        }
        if (url != null) {
            t.append("\n").append(button).append(": ").append(url).append("\n");
        }
        t.append("\n").append(Texts.get("email.thanks")).append("\n").append(Texts.get("email.signoff", firm))
                .append("\n\n").append(Texts.get("email.footer"));

        // HTML part: large text, one item per row, amounts on the right, one big button.
        StringBuilder h = new StringBuilder();
        h.append("<!doctype html><html><body style=\"margin:0;padding:0;background:#f4f4f4;\">")
                .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"background:#f4f4f4;\">")
                .append("<tr><td align=\"center\" style=\"padding:16px;\">")
                .append("<table role=\"presentation\" width=\"100%\" cellpadding=\"0\" cellspacing=\"0\" style=\"max-width:560px;")
                .append("background:#ffffff;border-radius:8px;font-family:Arial,Helvetica,sans-serif;color:#222222;\">")
                .append("<tr><td style=\"padding:24px 24px 8px 24px;font-size:20px;\">").append(esc(hello)).append("</td></tr>");
        if (a.message() != null) {
            h.append("<tr><td style=\"padding:8px 24px;font-size:18px;line-height:1.5;\">").append(esc(a.message()))
                    .append("</td></tr>");
        }
        if (!a.lines().isEmpty()) {
            h.append("<tr><td style=\"padding:8px 24px;\"><table role=\"presentation\" width=\"100%\" cellpadding=\"0\" ")
                    .append("cellspacing=\"0\" style=\"border-collapse:collapse;\">");
            for (Alert.Line l : a.lines()) {
                h.append("<tr><td style=\"padding:12px 8px 12px 0;border-bottom:1px solid #e5e5e5;font-size:18px;\">")
                        .append("<strong>").append(esc(l.who())).append("</strong>");
                if (l.detail() != null) {
                    h.append("<br><span style=\"font-size:15px;color:#666666;\">").append(esc(l.detail())).append("</span>");
                }
                h.append("</td><td align=\"right\" style=\"padding:12px 0;border-bottom:1px solid #e5e5e5;font-size:20px;")
                        .append("white-space:nowrap;\"><strong>")
                        .append(l.amountPaise() == null ? "" : esc(Money.formatIndian(l.amountPaise())))
                        .append("</strong></td></tr>");
            }
            if (a.totalPaise() != null && a.lines().size() > 1) {
                h.append("<tr><td style=\"padding:12px 8px 12px 0;font-size:18px;\">").append(esc(Texts.get("email.total")))
                        .append("</td><td align=\"right\" style=\"padding:12px 0;font-size:22px;white-space:nowrap;\"><strong>")
                        .append(esc(Money.formatIndian(a.totalPaise()))).append("</strong></td></tr>");
            }
            h.append("</table></td></tr>");
        }
        if (url != null) {
            h.append("<tr><td align=\"center\" style=\"padding:20px 24px;\"><a href=\"").append(esc(url))
                    .append("\" style=\"display:inline-block;background:#1565c0;color:#ffffff;text-decoration:none;")
                    .append("font-size:20px;font-weight:bold;padding:14px 32px;border-radius:8px;\">").append(esc(button))
                    .append("</a></td></tr>");
        }
        h.append("<tr><td style=\"padding:8px 24px 24px 24px;font-size:17px;line-height:1.5;\">")
                .append(esc(Texts.get("email.thanks"))).append("<br>").append(esc(Texts.get("email.signoff", firm)))
                .append("</td></tr></table>")
                .append("<p style=\"font-family:Arial,Helvetica,sans-serif;font-size:13px;color:#888888;\">")
                .append(esc(Texts.get("email.footer"))).append("</p>")
                .append("</td></tr></table></body></html>");
        return new Email(subject, t.toString(), h.toString());
    }

    static String firstName(String fullName) {
        if (fullName == null || fullName.isBlank()) {
            return "";
        }
        return fullName.strip().split("\\s+")[0];
    }

    private static String url(String baseUrl, String link) {
        if (link == null) {
            return null;
        }
        String base = baseUrl == null ? "" : baseUrl.replaceAll("/+$", "");
        return base + link;
    }

    static String esc(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(s.length());
        for (char c : s.toCharArray()) {
            switch (c) {
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '&' -> out.append("&amp;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(c);
            }
        }
        return out.toString();
    }
}
