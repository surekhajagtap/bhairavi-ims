package in.bhairavi.app.investment;

import static in.bhairavi.app.support.AuthClient.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import in.bhairavi.app.investment.application.InvestmentNoteService;
import in.bhairavi.app.investment.application.InvestmentNoteService.Digits;
import in.bhairavi.app.investment.domain.Investment;
import in.bhairavi.app.investment.infra.InvestmentRepository;
import in.bhairavi.app.support.AuthClient;
import in.bhairavi.app.support.IntegrationTest;
import in.bhairavi.app.support.TestOtpSender;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import tools.jackson.databind.json.JsonMapper;

/**
 * Investment note (INVT-06, 07) for both client samples: fixed term 06/10/2025 ₹5,00,000 / 42 months, and monthly
 * ₹10,00,000 at 2 % paid on the 6th by PhonePe. A real Gotenberg makes the PDF.
 */
class InvestmentNoteTest extends IntegrationTest {

    static final GenericContainer<?> GOTENBERG = new GenericContainer<>("gotenberg/gotenberg:8").withExposedPorts(3000)
            .waitingFor(Wait.forHttp("/health").forStatusCode(200));

    static {
        GOTENBERG.start();
    }

    @DynamicPropertySource
    static void gotenberg(DynamicPropertyRegistry registry) {
        registry.add("bhairavi.pdf.gotenberg-url", () -> "http://" + GOTENBERG.getHost() + ":" + GOTENBERG.getMappedPort(3000));
    }

    private static final AtomicInteger SEQ = new AtomicInteger(900);
    private static final long LAKH = 100_000L * 100;

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    TestOtpSender otp;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    InvestmentNoteService notes;
    @Autowired
    InvestmentRepository investments;

    AuthClient auth;
    String owner;
    String bankAccount;

    @BeforeEach
    void setUp() throws Exception {
        auth = new AuthClient(mvc, json, otp);
        owner = auth.loginOwner();
        send(put("/api/v1/settings/firm"), owner, Map.of("name", "BHAIRAVI INVESTOR'S", "address",
                "Shop No.1, Kanyaratna Building, Lohoner, Tal Deola, Dist Nashik 423301", "phone", "9921036489",
                "proprietorName", "Daulat Shewale", "proprietorNameMr", "दौलत अरुण शेवाळे", "proprietorMobile", "9921036489"))
                .andExpect(status().isOk());
    }

    @Test
    void fixedTermSampleNote() throws Exception {
        String investor = investor("ASHOK BHIKA MORE", "अशोक भिका मोरे", "587113648020");
        Map<String, Object> terms = new HashMap<>(Map.of("type", "FIXED", "amount", 5 * LAKH, "investDate", "2025-10-06",
                "tenureType", "FIXED_MONTHS", "tenureMonths", 42, "maturityAmount", 10 * LAKH));
        String id = active(investor, terms, "CASH");

        String html = notes.html(load(id), Digits.ENGLISH);
        assertThat(html).contains("FTIN").contains("Date:</span> <span>06/10/2025")
                .contains("ASHOK BHIKA MORE")
                .contains("500000/-(Five Lac Rs Only)")
                .containsPattern("UID: <span>XXXX XXXX 802\\d<").doesNotContain("5871")   // masked Aadhaar (decision A)
                .contains("INVESTMENT MODE:</span> <span>CASH")
                .contains("Cheque Amount: <span>1000000/-").contains("Date: <span>06/04/2029")
                .containsPattern("A/c No.: <span>6031225\\d{4}<")   // firm account in full on the note (owner, 14 Dec 2026)
                .contains("दिनांक 06/10/2025 रोजी अशोक भिका मोरे यांनी 500000/-(पाच लाख रुपये मात्र) गुंतवले.")
                .contains("कालावधी : सदर गुंतवणूक ही साडेतीन वर्षे (42 महिने) फिक्स गुंतवणूक असेल.")
                .contains("500000/-(पाच लाख मुद्दल)+ 500000/-(पाच लाख नफा) असे एकूण 1000000/- दहा लाख रुपये दिनांक 06/04/2029 रोजी")
                .contains("लिहून घेणार").contains("दौलत अरुण शेवाळे")
                .contains("THINK EQUITY !     THINK BHAIRAVI INVESTORS!!")
                .contains("Prop. <span>Daulat Shewale</span>");

        // Marathi digits, as on the fixed-term sample: clauses and the cheque number.
        String mr = notes.html(load(id), Digits.MARATHI);
        assertThat(mr).contains("साडेतीन वर्षे (४२ महिने)").contains("दिनांक ०६/०४/२०२९ रोजी")
                .contains("500000/-(Five Lac Rs Only)"); // the English part keeps English digits

        byte[] pdf = mvc.perform(get("/api/v1/investments/" + id + "/note.pdf?digits=MARATHI").with(bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "application/pdf"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("inline; filename=\"Note-FTIN")))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
        assertThat(pdf.length).isGreaterThan(20_000);
        Files.createDirectories(Path.of("target/notes"));
        Files.write(Path.of("target/notes/sample-fixed-term.pdf"), pdf);
        assertThat(jdbc.queryForObject("select count(*) from audit_log where action = 'NOTE_PDF' and entity_id = ?::uuid",
                Long.class, id)).isEqualTo(1);
    }

    @Test
    void monthlySampleNote() throws Exception {
        String investor = investor("RAMESH PATIL", "रमेश पाटील", "123456789012");
        Map<String, Object> terms = new HashMap<>(Map.of("type", "MONTHLY", "amount", 10 * LAKH, "rateBp", 200,
                "rateBasis", "PER_MONTH", "frequency", "MONTHLY", "payoutDay", 6, "investDate", "2025-08-27",
                "tenureType", "OPEN", "noticeDays", 30));
        String id = active(investor, terms, "NEFT");
        String html = notes.html(load(id), Digits.ENGLISH);
        assertThat(html).contains("MOIN").contains("1000000/-(Ten Lac Rs Only)")
                // Word for word as on the signed sample MOIN027/2025.
                .contains("दिनांक 27/08/2025 रोजी रमेश पाटील यांनी 1000000/-(दहा लाख रुपये मात्र) गुंतवले.")
                .contains("दर मासिक व्याज 2% प्रमाणे 20000/- रुपये(वीस हजार) मिळतील.")
                .contains("कालावधी : सदर गुंतवणूक ही फिक्स वेळेसाठी नसेल परंतु गुंतवणूक काढण्याआधी एक महिना आधी कळविणे बंधनकारक असेल.")
                .contains("परतावा : दरमहा दि. 06 रोजी फोन पे वर पाठविण्यात येईल.")
                .contains("Cheque Amount: <span>1000000/-").contains("Date: <span>BLANK");
        byte[] pdf = mvc.perform(get("/api/v1/investments/" + id + "/note.pdf?download=true").with(bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment;")))
                .andReturn().getResponse().getContentAsByteArray();
        Files.createDirectories(Path.of("target/notes"));
        Files.write(Path.of("target/notes/sample-monthly.pdf"), pdf);
    }

    /** Owner, 14 Dec 2026: the first copy is saved and never changes; a correction is a new version with a reason. */
    @Test
    void savedCopyNeverChangesAndACorrectionKeepsTheOldOne() throws Exception {
        String investor = investor("SAVED COPY", "सेव्ह कॉपी", null);
        Map<String, Object> terms = new HashMap<>(Map.of("type", "FIXED", "amount", 5 * LAKH, "investDate", "2025-10-06",
                "tenureType", "FIXED_MONTHS", "tenureMonths", 42, "maturityAmount", 10 * LAKH));
        String id = active(investor, terms, "CASH");

        // Saved right after approval, with its SHA-256.
        var saved = json.readTree(mvc.perform(get("/api/v1/investments/" + id + "/notes").with(bearer(owner)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(saved).hasSize(1);
        assertThat(saved.get(0).get("digits").asString()).isEqualTo("ENGLISH");
        assertThat(saved.get(0).get("version").asInt()).isEqualTo(1);
        assertThat(saved.get(0).get("sha256").asString()).matches("[0-9a-f]{64}");

        byte[] first = download(id, "ENGLISH");
        assertThat(java.security.MessageDigest.getInstance("SHA-256").digest(first))
                .isEqualTo(java.util.HexFormat.of().parseHex(saved.get(0).get("sha256").asString()));

        // Changed wording does not change the saved note.
        send(put("/api/v1/note-templates/TAGLINE/en"), owner, Map.of("body", "Changed tagline")).andExpect(status().isOk());
        try {
            assertThat(download(id, "ENGLISH")).isEqualTo(first);
            // Marathi digits: saved the first time someone asks for it, then the same each time.
            byte[] mr = download(id, "MARATHI");
            assertThat(download(id, "MARATHI")).isEqualTo(mr);

            // Correction: only approvers, and only with a reason; old versions stay.
            send(post("/api/v1/investments/" + id + "/notes/remake"), staffToken(), Map.of("reason", "x"))
                    .andExpect(status().isForbidden());
            send(post("/api/v1/investments/" + id + "/notes/remake"), owner, Map.of("reason", " "))
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("NOTE_REASON_REQUIRED"));
            send(post("/api/v1/investments/" + id + "/notes/remake"), owner, Map.of("reason", "Address corrected"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
            assertThat(download(id, "ENGLISH")).isNotEqualTo(first);
            var all = json.readTree(mvc.perform(get("/api/v1/investments/" + id + "/notes").with(bearer(owner)))
                    .andReturn().getResponse().getContentAsString());
            assertThat(all.findValuesAsString("digits")).containsExactly("ENGLISH", "ENGLISH", "MARATHI", "MARATHI");
            assertThat(jdbc.queryForObject("select count(*) from audit_log where entity_id = ?::uuid and action = 'NOTE_REMADE' "
                    + "and after_json->>'reason' = 'Address corrected'", Long.class, id)).isEqualTo(2);
            assertThat(jdbc.queryForObject("select count(*) from audit_log where entity_id = ?::uuid and action = 'NOTE_SAVED'",
                    Long.class, id)).isEqualTo(2);
        } finally {
            send(put("/api/v1/note-templates/TAGLINE/en"), owner, Map.of("body", "Way to Grow Your Wealth …"))
                    .andExpect(status().isOk());
        }
    }

    private byte[] download(String id, String digits) throws Exception {
        return mvc.perform(get("/api/v1/investments/" + id + "/note.pdf?digits=" + digits).with(bearer(owner)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
    }

    @Test
    void draftsHaveNoNoteAndOthersCannotSeeIt() throws Exception {
        String investor = investor("DRAFT PERSON", null, null);
        Map<String, Object> terms = new HashMap<>(Map.of("type", "MONTHLY", "amount", 10 * LAKH, "rateBp", 200,
                "rateBasis", "PER_MONTH", "frequency", "MONTHLY", "payoutDay", 6, "investDate", "2025-08-27",
                "tenureType", "OPEN", "noticeDays", 30));
        String draft = created(investor, terms, "CASH");
        mvc.perform(get("/api/v1/investments/" + draft + "/note.pdf").with(bearer(owner)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("NOTE_NOT_READY"));

        String other = staffToken();
        mvc.perform(get("/api/v1/investments/" + active(investor, terms, "CASH") + "/note.pdf").with(bearer(other)))
                .andExpect(status().is4xxClientError()); // not their investment
    }

    @Test
    void superAdminChangesTheWording() throws Exception {
        String other = staffToken();
        send(put("/api/v1/note-templates/FOOTER/en"), other, Map.of("body", "x")).andExpect(status().isForbidden());
        List<String> keys = json.readTree(mvc.perform(get("/api/v1/note-templates").with(bearer(owner)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).findValuesAsString("key");
        assertThat(keys).contains("INVEST_LINE", "FIXED_RETURN", "MONTHLY_RETURN", "FOOTER", "TAGLINE");

        send(put("/api/v1/note-templates/TAGLINE/en"), owner, Map.of("body", "Way to Grow Your Wealth !"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.body").value("Way to Grow Your Wealth !"));
        String investor = investor("TAG LINE", null, null);
        Map<String, Object> terms = new HashMap<>(Map.of("type", "FIXED", "amount", 5 * LAKH, "investDate", "2025-10-06",
                "tenureType", "FIXED_MONTHS", "tenureMonths", 42, "maturityAmount", 10 * LAKH));
        assertThat(notes.html(load(active(investor, terms, "CASH")), Digits.ENGLISH)).contains("Way to Grow Your Wealth !");
        send(put("/api/v1/note-templates/TAGLINE/en"), owner, Map.of("body", "Way to Grow Your Wealth …"))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select count(*) from audit_log where entity_type = 'NOTE_TEMPLATE'", Long.class))
                .isGreaterThanOrEqualTo(2);
    }

    // ------------------------------------------------------------------------------------------ helpers

    private Investment load(String id) {
        return investments.findById(UUID.fromString(id)).orElseThrow();
    }

    private String investor(String nameEn, String nameMr, String aadhaar) throws Exception {
        int n = SEQ.incrementAndGet();
        Map<String, Object> body = new HashMap<>(Map.of("nameEn", nameEn, "mobile", "81" + String.format("%08d", n),
                "address", "At Post Dundhe Tal Baglan Dist. Nashik"));
        if (nameMr != null) {
            body.put("nameMr", nameMr);
        }
        if (aadhaar != null) {
            body.put("aadhaar", aadhaar.substring(0, 11) + (n % 10)); // unique per run, still 12 digits
        }
        return json.readTree(send(post("/api/v1/investors"), owner, body).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("investor").get("id").asString();
    }

    private String created(String investor, Map<String, Object> terms, String mode) throws Exception {
        return json.readTree(send(post("/api/v1/investments"), owner, Map.of("investorId", investor, "terms", terms,
                "mode", mode, "payoutMode", "PHONEPE", "securityChequeId", cheque()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asString();
    }

    private String active(String investor, Map<String, Object> terms, String mode) throws Exception {
        String id = created(investor, terms, mode);
        mvc.perform(post("/api/v1/investments/" + id + "/activate").with(bearer(owner))).andExpect(status().isOk());
        return id;
    }

    private String staffToken() throws Exception {
        int n = SEQ.incrementAndGet();
        Map<String, Object> body = Map.of("name", "Note Staff " + n, "mobile", "80" + String.format("%08d", n),
                "email", "note" + n + "@test.local", "role", "EMPLOYEE", "password", "password-" + n);
        send(post("/api/v1/users"), owner, body).andExpect(status().isCreated());
        return auth.login((String) body.get("mobile"), (String) body.get("password"), (String) body.get("email"));
    }

    private String cheque() throws Exception {
        if (bankAccount == null) {
            bankAccount = json.readTree(send(post("/api/v1/bank-accounts"), owner, Map.of("bank", "Bank of Maharashtra",
                    "branch", "Lohoner", "accountNo", "6031225" + String.format("%04d", SEQ.incrementAndGet()), "ifsc", "MAHB0001234"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asString();
        }
        String no = String.format("%06d", 9_000 + SEQ.incrementAndGet());
        String book = json.readTree(send(post("/api/v1/cheque-books"), owner, Map.of("bankAccountId", bankAccount,
                "firstNo", no, "lastNo", no)).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString()).get("id").asString();
        return json.readTree(mvc.perform(get("/api/v1/cheque-leaves?bookId=" + book).with(bearer(owner)))
                .andReturn().getResponse().getContentAsString()).get("content").get(0).get("id").asString();
    }

    private ResultActions send(MockHttpServletRequestBuilder req, String token, Object body) throws Exception {
        return mvc.perform(req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body))
                .with(bearer(token)));
    }
}
