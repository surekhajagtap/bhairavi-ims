package in.bhairavi.app.cheque;

import static in.bhairavi.app.support.AuthClient.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import in.bhairavi.app.support.AuthClient;
import in.bhairavi.app.support.IntegrationTest;
import in.bhairavi.app.support.TestOtpSender;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Cheque register: CHQ-01..05, 07, 08, the issue lock (TRD 6.3, PRD 6 "Cheque lock") and INVT-05. */
class ChequeApiTest extends IntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger(0);
    private static final long LAKH = 100_000L * 100;

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    TestOtpSender otp;
    @Autowired
    JdbcTemplate jdbc;

    AuthClient auth;
    String owner;

    @BeforeEach
    void setUp() throws Exception {
        auth = new AuthClient(mvc, json, otp);
        owner = auth.loginOwner();
    }

    // ------------------------------------------------------------------------------------------ CHQ-01, 02, 08

    @Test
    void booksGetOneLeafPerNumberKeepingLeadingZeros() throws Exception {
        String account = account();
        JsonNode book = book(account, "006276", "006325");
        assertThat(book.get("leafCount").asInt()).isEqualTo(50);
        assertThat(book.get("range").asString()).isEqualTo("006276-006325");
        assertThat(book.get("available").asLong()).isEqualTo(50);
        assertThat(book.get("lowLeaves").asBoolean()).isFalse();

        JsonNode leaves = getJson("/api/v1/cheque-leaves?bookId=" + book.get("id").asString() + "&size=100", owner);
        assertThat(leaves.get("totalElements").asLong()).isEqualTo(50);
        assertThat(leaves.get("content").get(0).get("chequeNo").asString()).isEqualTo("006276");
        assertThat(leaves.get("content").get(49).get("chequeNo").asString()).isEqualTo("006325");

        send(post("/api/v1/cheque-books"), owner, Map.of("bankAccountId", account, "firstNo", "006300", "lastNo", "006310"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CHEQUE_RANGE_OVERLAPS"));
        send(post("/api/v1/cheque-books"), owner, Map.of("bankAccountId", account, "firstNo", "10", "lastNo", "5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CHEQUE_RANGE_INVALID"));
        send(post("/api/v1/cheque-books"), owner, Map.of("bankAccountId", account, "firstNo", "1", "lastNo", "900"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void accountNumberIsEncryptedAndMasked() throws Exception {
        String account = account();
        String stored = jdbc.queryForObject("select account_no_enc from bank_account where id = ?::uuid", String.class, account);
        assertThat(stored).startsWith("v1:");
        TestUser viewer = staffWithChequeRights("CHEQUE:VIEW");
        JsonNode list = getJson("/api/v1/bank-accounts", viewer.token);
        list.forEach(a -> assertThat(a.get("accountNo").asString()).startsWith("XXXX"));
    }

    @Test
    void lowLeavesWarningBelowFive() throws Exception {
        String account = account();
        JsonNode book = book(account, "100", "105");
        assertThat(book.get("lowLeaves").asBoolean()).isFalse();
        issue(firstAvailable(book), "Loan PDC to Patil").andExpect(status().isOk());
        issue(firstAvailable(book), "Loan PDC to Patil").andExpect(status().isOk());
        JsonNode books = getJson("/api/v1/cheque-books?bankAccountId=" + account, owner);
        assertThat(books.get(0).get("available").asLong()).isEqualTo(4);
        assertThat(books.get(0).get("lowLeaves").asBoolean()).isTrue();
    }

    // ------------------------------------------------------------------------------------------ CHQ-03, 04 lock

    @Test
    void aLeafIsIssuedOnlyOnceAndTheSecondSaveGetsAClearMessage() throws Exception {
        JsonNode book = book(account(), "200", "209");
        String leaf = firstAvailable(book);
        JsonNode issued = json.readTree(issue(leaf, "Shinde Finance").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(issued.get("status").asString()).isEqualTo("ISSUED");
        assertThat(issued.get("chequeDate").isNull()).isTrue(); // BLANK

        issue(leaf, "Someone else")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CHEQUE_ALREADY_ISSUED"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("already issued")));

        assertThat(jdbc.queryForObject("select count(*) from audit_log where entity_type = 'CHEQUE_LEAF' and action = 'ISSUE' "
                + "and entity_id = ?::uuid", Long.class, leaf)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from cheque_event where leaf_id = ?::uuid and event = 'ISSUED'",
                Long.class, leaf)).isEqualTo(1);
    }

    @Test
    void issuingTheSameLeafFromTwoScreensAtOnceLetsOnlyOneWin() throws Exception {
        JsonNode book = book(account(), "300", "309");
        String leaf = firstAvailable(book);
        int screens = 6;
        CountDownLatch go = new CountDownLatch(1);
        List<Future<Integer>> results = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(screens)) {
            for (int i = 0; i < screens; i++) {
                int n = i;
                results.add(pool.submit(() -> {
                    go.await();
                    return issue(leaf, "Screen " + n).andReturn().getResponse().getStatus();
                }));
            }
            go.countDown();
            List<Integer> codes = new ArrayList<>();
            for (Future<Integer> f : results) {
                codes.add(f.get());
            }
            assertThat(codes).containsOnlyOnce(200);
            assertThat(codes.stream().filter(c -> c == 409).count()).isEqualTo(screens - 1);
        }
        assertThat(jdbc.queryForObject("select count(*) from cheque_event where leaf_id = ?::uuid", Long.class, leaf))
                .isEqualTo(1);
    }

    @Test
    void securityChequeOnlyThroughTheInvestment() throws Exception {
        String leaf = firstAvailable(book(account(), "400", "404"));
        send(post("/api/v1/cheque-leaves/" + leaf + "/issue"), owner, Map.of("purpose", "INVESTMENT_SECURITY", "issuedTo", "X"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CHEQUE_ISSUE_INVALID"));
    }

    // ------------------------------------------------------------------------------------------ CHQ-05

    @Test
    void statusChangesNeedARemarkAndFollowTheAllowedSteps() throws Exception {
        JsonNode book = book(account(), "500", "509");
        String unused = firstAvailable(book);
        send(post("/api/v1/cheque-leaves/" + unused + "/status"), owner, Map.of("status", "NOT_PRESENT"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REMARK_REQUIRED"));
        changeStatus(unused, "NOT_PRESENT", "Leaf torn out").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NOT_PRESENT"))
                .andExpect(jsonPath("$.colour").value("RED")); // owner: red = missing / not found
        changeStatus(unused, "AVAILABLE", "Found it").andExpect(status().isOk())
                .andExpect(jsonPath("$.colour").doesNotExist());

        String issued = firstAvailable(book);
        issue(issued, "Shinde").andExpect(status().isOk());
        changeStatus(issued, "STOPPED", "Lost").andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CHEQUE_STATUS_NOT_ALLOWED"));
        changeStatus(issued, "STOP_REQUIRED", "Lost by party").andExpect(status().isOk());
        changeStatus(issued, "STOPPED", "Bank confirmed stop").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("STOPPED"));
        changeStatus(issued, "AVAILABLE", "x").andExpect(status().isConflict());

        send(post("/api/v1/cheque-leaves/" + issued + "/colour"), owner, Map.of("colour", "RED"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.colour").value("RED"));
        assertThat(jdbc.queryForObject("select count(*) from audit_log where entity_type = 'CHEQUE_LEAF' "
                + "and action = 'UPDATE' and entity_id = ?::uuid", Long.class, issued)).isGreaterThanOrEqualTo(3);
    }

    // ------------------------------------------------------------------------------------------ CHQ-07

    @Test
    void excelExportHasABlockPerBookInTheClientFormat() throws Exception {
        String account = account();
        JsonNode book = book(account, "6276", "6280");
        String leaf = firstAvailable(book);
        send(post("/api/v1/cheque-leaves/" + leaf + "/issue"), owner, Map.of("purpose", "LOAN_PDC",
                "issuedTo", "Shinde Finance", "amount", 2 * LAKH, "maturityDate", "2027-03-31", "remark", "PDC 1"))
                .andExpect(status().isOk());
        send(post("/api/v1/cheque-leaves/" + leaf + "/colour"), owner, Map.of("colour", "GREEN")).andExpect(status().isOk());
        book(account, "6281", "6282");

        MvcResult res = mvc.perform(get("/api/v1/cheque-leaves/export.xlsx?bankAccountId=" + account).with(bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("cheque-register-")))
                .andReturn();
        try (XSSFWorkbook wb = new XSSFWorkbook(new ByteArrayInputStream(res.getResponse().getContentAsByteArray()))) {
            Sheet s = wb.getSheetAt(0);
            assertThat(s.getRow(0).getCell(0).getStringCellValue()).isEqualTo("6276-6280");
            Row head = s.getRow(1);
            assertThat(List.of(0, 1, 2, 3, 4, 5).stream().map(c -> head.getCell(c).getStringCellValue()).toList())
                    .containsExactly("Cheque Date", "Chq Maturity Date", "Cheque No.", "Cheque Issue To", "Amount", "Remark");
            Row first = s.getRow(2);
            assertThat(first.getCell(0).getStringCellValue()).isEqualTo("BLANK");
            assertThat(first.getCell(1).getStringCellValue()).isEqualTo("31/03/2027");
            assertThat(first.getCell(2).getStringCellValue()).isEqualTo("6276");
            assertThat(first.getCell(3).getStringCellValue()).isEqualTo("Shinde Finance");
            assertThat(first.getCell(4).getNumericCellValue()).isEqualTo(200_000.0);
            assertThat(first.getCell(0).getCellStyle().getFillPattern()).isEqualTo(FillPatternType.SOLID_FOREGROUND);
            assertThat(s.getRow(3).getCell(2).getStringCellValue()).isEqualTo("6277");
            // second book after the 5 leaves of the first and a blank row
            assertThat(s.getRow(8).getCell(0).getStringCellValue()).isEqualTo("6281-6282");
        }
        assertThat(jdbc.queryForObject("select count(*) from audit_log where action = 'EXPORT' and entity_type = 'CHEQUE_REGISTER' "
                + "and entity_id = ?::uuid", Long.class, account)).isEqualTo(1);
    }

    // ------------------------------------------------------------------------------------------ INVT-05

    @Test
    void securityChequeIsIssuedAndLockedWhenTheInvestmentIsActivated() throws Exception {
        String leaf = firstAvailable(book(account(), "700", "709"));
        String investor = investor();
        String id = createInvestment(investor, monthlyTerms(), leaf);
        assertThat(leafStatus(leaf)).isEqualTo("AVAILABLE"); // a draft does not lock the cheque yet

        JsonNode active = postOk("/api/v1/investments/" + id + "/activate", owner);
        assertThat(active.get("securityCheque").get("status").asString()).isEqualTo("ISSUED");
        Map<String, Object> row = jdbc.queryForMap("select purpose, amount, cheque_date, investment_id::text as inv, issued_to "
                + "from cheque_leaf where id = ?::uuid", leaf);
        assertThat(row).containsEntry("purpose", "INVESTMENT_SECURITY").containsEntry("amount", 10 * LAKH)
                .containsEntry("inv", id);
        assertThat(row.get("cheque_date")).isNull(); // monthly: principal, date BLANK
        assertThat((String) row.get("issued_to")).contains("(C");

        // The cheque cannot be chosen again.
        send(post("/api/v1/investments"), owner, Map.of("investorId", investor, "terms", monthlyTerms(), "mode", "NEFT",
                "securityChequeId", leaf))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("CHEQUE_NOT_AVAILABLE"));
    }

    @Test
    void fixedTermSecurityChequeIsTheMaturityAmountDatedOnMaturity() throws Exception {
        String leaf = firstAvailable(book(account(), "800", "804"));
        Map<String, Object> fixed = new HashMap<>(Map.of("type", "FIXED", "amount", 5 * LAKH, "investDate", "2025-10-06",
                "tenureType", "FIXED_MONTHS", "tenureMonths", 42, "maturityAmount", 10 * LAKH));
        String id = createInvestment(investor(), fixed, leaf);
        postOk("/api/v1/investments/" + id + "/activate", owner);
        Map<String, Object> row = jdbc.queryForMap("select amount, cheque_date::text as cd, maturity_date::text as md "
                + "from cheque_leaf where id = ?::uuid", leaf);
        assertThat(row).containsEntry("amount", 10 * LAKH).containsEntry("cd", "2029-04-06").containsEntry("md", "2029-04-06");
    }

    @Test
    void ifTheChequeWasTakenFirstActivationFailsAndNothingIsSaved() throws Exception {
        String leaf = firstAvailable(book(account(), "900", "904"));
        String investor = investor();
        String a = createInvestment(investor, monthlyTerms(), leaf);
        String b = createInvestment(investor, monthlyTerms(), leaf); // both drafts picked the same unused cheque
        postOk("/api/v1/investments/" + a + "/activate", owner);

        mvc.perform(post("/api/v1/investments/" + b + "/activate").with(bearer(owner)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CHEQUE_ALREADY_ISSUED"));
        JsonNode still = getJson("/api/v1/investments/" + b, owner);
        assertThat(still.get("status").asString()).isEqualTo("DRAFT");
        assertThat(still.get("refNo").isNull()).isTrue();
    }

    // ------------------------------------------------------------------------------------------ 403

    @Test
    void everyEndpointNeedsItsPermission() throws Exception {
        TestUser plain = staffWithChequeRights(); // employees hold no cheque rights
        String account = account();
        String leaf = firstAvailable(book(account, "1000", "1004"));
        List<MockHttpServletRequestBuilder> calls = List.of(
                get("/api/v1/bank-accounts"),
                body(post("/api/v1/bank-accounts"), Map.of("bank", "SBI", "accountNo", "123456789", "ifsc", "SBIN0001234")),
                body(patch("/api/v1/bank-accounts/" + account), Map.of("bank", "SBI", "ifsc", "SBIN0001234", "active", true)),
                get("/api/v1/cheque-books"),
                body(post("/api/v1/cheque-books"), Map.of("bankAccountId", account, "firstNo", "1", "lastNo", "2")),
                get("/api/v1/cheque-leaves"),
                get("/api/v1/cheque-leaves/available"),
                body(post("/api/v1/cheque-leaves/" + leaf + "/issue"), Map.of("purpose", "OTHER", "issuedTo", "X")),
                body(post("/api/v1/cheque-leaves/" + leaf + "/status"), Map.of("status", "CANCELLED", "remark", "x")),
                body(post("/api/v1/cheque-leaves/" + leaf + "/colour"), Map.of("colour", "RED")),
                get("/api/v1/cheque-leaves/export.xlsx"));
        for (MockHttpServletRequestBuilder call : calls) {
            mvc.perform(call.with(bearer(plain.token))).andExpect(status().isForbidden());
        }
    }

    // ------------------------------------------------------------------------------------------ helpers

    record TestUser(UUID id, String token) {
    }

    private String account() throws Exception {
        int n = SEQ.incrementAndGet();
        JsonNode a = json.readTree(send(post("/api/v1/bank-accounts"), owner, Map.of("bank", "SBI Lohoner " + n,
                "branch", "Lohoner", "accountNo", "3" + String.format("%010d", n), "ifsc", "sbin0001234"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        return a.get("id").asString();
    }

    private JsonNode book(String account, String first, String last) throws Exception {
        return json.readTree(send(post("/api/v1/cheque-books"), owner, Map.of("bankAccountId", account, "firstNo", first,
                "lastNo", last)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private String firstAvailable(JsonNode book) throws Exception {
        return getJson("/api/v1/cheque-leaves?status=AVAILABLE&bookId=" + book.get("id").asString(), owner)
                .get("content").get(0).get("id").asString();
    }

    private ResultActions issue(String leaf, String to) throws Exception {
        return send(post("/api/v1/cheque-leaves/" + leaf + "/issue"), owner, Map.of("purpose", "LOAN_PDC", "issuedTo", to));
    }

    private ResultActions changeStatus(String leaf, String to, String remark) throws Exception {
        return send(post("/api/v1/cheque-leaves/" + leaf + "/status"), owner, Map.of("status", to, "remark", remark));
    }

    private String leafStatus(String leaf) {
        return jdbc.queryForObject("select status from cheque_leaf where id = ?::uuid", String.class, leaf);
    }

    private String investor() throws Exception {
        int n = SEQ.incrementAndGet();
        JsonNode saved = json.readTree(send(post("/api/v1/investors"), owner,
                Map.of("nameEn", "Cheque Investor " + n, "mobile", "86" + String.format("%08d", n)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        return saved.get("investor").get("id").asString();
    }

    private static Map<String, Object> monthlyTerms() {
        return new HashMap<>(Map.of("type", "MONTHLY", "amount", 10 * LAKH, "rateBp", 200, "rateBasis", "PER_MONTH",
                "frequency", "MONTHLY", "payoutDay", 6, "investDate", "2025-08-27", "tenureType", "OPEN", "noticeDays", 30));
    }

    private String createInvestment(String investor, Map<String, Object> terms, String leaf) throws Exception {
        JsonNode created = json.readTree(send(post("/api/v1/investments"), owner, Map.of("investorId", investor,
                "terms", terms, "mode", "NEFT", "securityChequeId", leaf))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        return created.get("id").asString();
    }

    private TestUser staffWithChequeRights(String... codes) throws Exception {
        int n = SEQ.incrementAndGet();
        Map<String, Object> body = Map.of("name", "Cheque Staff " + n, "mobile", "94" + String.format("%08d", n),
                "email", "chq-staff" + n + "@test.local", "role", codes.length == 0 ? "EMPLOYEE" : "ADMIN",
                "password", "password-" + n);
        JsonNode created = json.readTree(send(post("/api/v1/users"), owner, body)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        UUID id = UUID.fromString(created.get("id").asString());
        if (codes.length > 0) {
            List<Map<String, Object>> perms = new ArrayList<>();
            for (String c : codes) {
                perms.add(Map.of("code", c));
            }
            send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/users/{id}/permissions", id),
                    owner, Map.of("permissions", perms)).andExpect(status().isOk());
        }
        return new TestUser(id, auth.login((String) body.get("mobile"), (String) body.get("password"), (String) body.get("email")));
    }

    private JsonNode postOk(String path, String token) throws Exception {
        return json.readTree(mvc.perform(post(path).with(bearer(token)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private MockHttpServletRequestBuilder body(MockHttpServletRequestBuilder req, Object body) throws Exception {
        return req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
    }

    private ResultActions send(MockHttpServletRequestBuilder req, String token, Object body) throws Exception {
        return mvc.perform(body(req, body).with(bearer(token)));
    }

    private JsonNode getJson(String path, String token) throws Exception {
        return json.readTree(mvc.perform(get(path).with(bearer(token)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }
}
