package in.bhairavi.app.notification.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import in.bhairavi.app.notification.Alert;
import org.junit.jupiter.api.Test;

/** Alerts and emails read easily for office staff: one item per line, simple words, one big button. */
class AlertTextTest {

    private static final Alert TWO_PAYMENTS = new Alert("2 payments due on Saturday, 9 Jan 2027",
            "Please pay these 2 investors on Saturday, 9 Jan 2027:",
            List.of(new Alert.Line("Ramesh Patil (C0001)", "Note No. MOIN001/2027", 2_000_000L, "/investments/a"),
                    new Alert.Line("Sunita More (C0002)", "Note No. MOIN002/2027", 1_500_000L, "/investments/b")),
            3_500_000L, "/payouts?due=WEEK");

    @Test
    void plainTextHasOneInvestorPerLineAndTheTotal() {
        assertThat(AlertText.plain(TWO_PAYMENTS).split("\n")).containsExactly(
                "Please pay these 2 investors on Saturday, 9 Jan 2027:",
                "• Ramesh Patil (C0001) – ₹20,000.00 (Note No. MOIN001/2027)",
                "• Sunita More (C0002) – ₹15,000.00 (Note No. MOIN002/2027)",
                "Total: ₹35,000.00");
    }

    @Test
    void emailIsFriendlyWithOneLinePerInvestorAndABigButton() {
        AlertText.Email e = AlertText.email(TWO_PAYMENTS, "Asha Shinde", "Bhairavi Investor's", "http://192.168.1.105:5173/");
        assertThat(e.subject()).isEqualTo("Bhairavi: 2 payments due on Saturday, 9 Jan 2027");
        assertThat(e.text()).isEqualTo("""
                Namaste Asha,

                Please pay these 2 investors on Saturday, 9 Jan 2027:

                • Ramesh Patil (C0001) – ₹20,000.00
                  Note No. MOIN001/2027
                • Sunita More (C0002) – ₹15,000.00
                  Note No. MOIN002/2027

                Total: ₹35,000.00

                Open in app: http://192.168.1.105:5173/payouts?due=WEEK

                Thank you,
                Bhairavi Investor's office

                This message was sent by the office app. You do not need to reply.""");
        // HTML: each investor in its own row, the total, a big button, apostrophes and names escaped.
        assertThat(e.html()).contains("Namaste Asha,")
                .contains("<strong>Ramesh Patil (C0001)</strong>").contains("<strong>Sunita More (C0002)</strong>")
                .contains("<strong>₹35,000.00</strong>")
                .contains("href=\"http://192.168.1.105:5173/payouts?due=WEEK\"").contains(">Open in app</a>")
                .contains("Bhairavi Investor&#39;s office");
        assertThat(e.html().split("border-bottom:1px solid #e5e5e5;font-size:18px")).hasSize(3); // two item rows
    }

    @Test
    void noTechnicalWords() {
        String all = AlertText.email(TWO_PAYMENTS, "Asha", null, "").text().toLowerCase();
        assertThat(all).doesNotContain("overdue", "utr", "tat", "ref.", "maturity", "null");
        assertThat(all).contains("bhairavi investor's office"); // firm name not set yet → default
    }

    @Test
    void htmlIsEscaped() {
        Alert a = Alert.of("Hi", "<script>x</script> & more", "/x");
        assertThat(AlertText.email(a, "A", "F", "").html()).contains("&lt;script&gt;x&lt;/script&gt; &amp; more")
                .doesNotContain("<script>");
    }
}
