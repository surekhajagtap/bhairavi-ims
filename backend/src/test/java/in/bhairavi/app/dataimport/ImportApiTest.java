package in.bhairavi.app.dataimport;

import static in.bhairavi.app.support.AuthClient.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import in.bhairavi.app.support.AuthClient;
import in.bhairavi.app.support.IntegrationTest;
import in.bhairavi.app.support.TestOtpSender;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Excel import of existing records: template, check (nothing saved), import (all or nothing), Ref. Nos. kept. */
class ImportApiTest extends IntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger(0);

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    TestOtpSender otp;
    @Autowired
    JdbcTemplate jdbc;

    String owner;

    @BeforeEach
    void setUp() throws Exception {
        owner = new AuthClient(mvc, json, otp).loginOwner();
    }

    @Test
    void templateHasInstructionsAndTheThreeSheets() throws Exception {
        byte[] file = mvc.perform(get("/api/v1/imports/template.xlsx").with(bearer(owner))).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            assertThat(wb.getSheet("Instructions").getRow(0).getCell(0).getStringCellValue()).isEqualTo("HOW TO FILL THIS FILE");
            assertThat(wb.getSheet("Investments").getRow(0).getCell(1).getStringCellValue()).isEqualTo("Ref. No. *");
            assertThat(wb.getSheet("Cheque books")).isNotNull();
            assertThat(wb.getSheet("Investors").getLastRowNum()).isZero(); // no example rows to import by mistake
        }
    }

    @Test
    void checkSavesNothingThenImportKeepsPaperRefNosAndContinuesNumbering() throws Exception {
        int n = SEQ.incrementAndGet();
        String account = "6031225" + String.format("%04d", 5000 + n);
        String first = String.format("%06d", 41000 + n * 10);
        String last = String.format("%06d", 41000 + n * 10 + 4);
        String mobileA = "74" + String.format("%08d", n * 2);
        String mobileB = "74" + String.format("%08d", n * 2 + 1);
        byte[] file = workbook(
                List.of(List.of("Bank of Maharashtra", "Lohoner", account, "MAHB0001234", first, last)),
                List.of(List.of("Ramesh Shankar Patil", "रमेश शंकर पाटील", mobileA, "", "At Post Lohoner", "15/03/1980", "", "587113648020"),
                        List.of("Ashok Bhika More", "अशोक भिका मोरे", mobileB)),
                List.of(List.of(mobileA, "MOIN027/2019", "Monthly", "27/08/2019", "10,00,000", "NEFT", "2", "month", "month",
                                "6", "", "", "30", "", "PhonePe", first, "", "06/11/2026"),
                        List.of(mobileB, "FTIN011/2019", "Fixed", "06/10/2019", "500000", "Cash", "", "", "", "", "", "42", "",
                                "1000000", "", String.format("%06d", Integer.parseInt(first) + 1))));

        JsonNode check = upload("/api/v1/imports/check", file);
        assertThat(check.get("problems")).isEmpty();
        assertThat(check.get("saved").asBoolean()).isFalse();
        assertThat(check.get("investors").asInt()).isEqualTo(2);
        assertThat(check.get("investments").asInt()).isEqualTo(2);
        assertThat(count("select count(*) from investment where ref_no = 'MOIN027/2019'")).isZero(); // nothing saved

        JsonNode done = upload("/api/v1/imports/run", file);
        assertThat(done.get("problems")).isEmpty();
        assertThat(done.get("saved").asBoolean()).isTrue();
        assertThat(done.get("chequeBooks").asInt()).isEqualTo(1);
        assertThat(done.get("cheques").asInt()).isEqualTo(5);
        assertThat(done.get("payoutsMarkedPaid").asInt()).isPositive();

        Map<String, Object> inv = jdbc.queryForMap("select status, type, amount, payout_mode from investment where ref_no = 'MOIN027/2019'");
        assertThat(inv).containsEntry("status", "ACTIVE").containsEntry("type", "MONTHLY").containsEntry("payout_mode", "PHONEPE");
        assertThat(((Number) inv.get("amount")).longValue()).isEqualTo(100_000_000L);
        assertThat(count("select count(*) from payout p join investment i on i.id = p.investment_id where i.ref_no = 'MOIN027/2019' "
                + "and p.status = 'PAID' and p.paid_ref = 'Before the app' and p.due_date > date '2026-11-06'")).isZero();
        assertThat(count("select count(*) from payout p join investment i on i.id = p.investment_id where i.ref_no = 'MOIN027/2019' "
                + "and p.status <> 'PAID' and p.due_date = date '2026-12-06'")).isEqualTo(1);
        assertThat(jdbc.queryForObject("select due_date::text from payout p join investment i on i.id = p.investment_id "
                + "where i.ref_no = 'FTIN011/2019' and p.kind = 'MATURITY'", String.class)).isEqualTo("2023-04-06");
        assertThat(count("select count(*) from cheque_leaf where cheque_no = '" + first + "' and status = 'ISSUED'")).isEqualTo(1);
        // Numbering continues after the paper numbers.
        assertThat(jdbc.queryForObject("select next_value from number_sequence where seq_key = 'MOIN' and period = '2019'",
                Long.class)).isEqualTo(28L);
        assertThat(jdbc.queryForObject("select next_value from number_sequence where seq_key = 'FTIN' and period = '2019'",
                Long.class)).isEqualTo(12L);
        assertThat(count("select count(*) from audit_log where action = 'IMPORT' and entity_type = 'DATA_IMPORT'")).isPositive();

        // The same file again: every row is refused, nothing changes.
        long investments = count("select count(*) from investment");
        JsonNode again = upload("/api/v1/imports/run", file);
        assertThat(again.get("saved").asBoolean()).isFalse();
        assertThat(again.get("problems").findValuesAsString("message"))
                .anySatisfy(m -> assertThat(m).contains("already in the app"));
        assertThat(count("select count(*) from investment")).isEqualTo(investments);
    }

    @Test
    void problemsAreListedPerRowAndNothingIsSaved() throws Exception {
        int n = SEQ.incrementAndGet();
        String goodMobile = "73" + String.format("%08d", n);
        byte[] file = workbook(List.of(),
                List.of(List.of("Good Person", "", goodMobile), List.of("No Mobile", "", ""),
                        List.of("Bad Date", "", "73" + String.format("%08d", n + 500), "", "", "31/31/1980")),
                List.of(List.of("7399999999", "MOIN001/2018", "Monthly", "01/01/2018", "100000", "Cash", "2", "", "", "1", "",
                        "", "", "", "", "999999"),
                        List.of(goodMobile, "ABC/12", "Monthly", "01/01/2018", "100000", "Cash", "2"),
                        List.of(goodMobile, "MOIN002/2018", "Weekly", "01/01/2018", "100000", "Cash", "2")));
        JsonNode r = upload("/api/v1/imports/run", file);
        assertThat(r.get("saved").asBoolean()).isFalse();
        List<String> lines = r.get("problems").valueStream()
                .map(p -> p.get("sheet").asString() + " " + p.get("row").asInt() + ": " + p.get("message").asString()).toList();
        assertThat(lines).anySatisfy(l -> assertThat(l).startsWith("Investors 3: ").contains("mobile"))
                .anySatisfy(l -> assertThat(l).startsWith("Investors 4: ").contains("is not a date"))
                .anySatisfy(l -> assertThat(l).startsWith("Investments 2: ").contains("No investor with mobile 7399999999"))
                .anySatisfy(l -> assertThat(l).startsWith("Investments 3: "))
                .anySatisfy(l -> assertThat(l).startsWith("Investments 4: ").contains("not one of the choices"));
        assertThat(count("select count(*) from investor where name_en = 'Good Person'")).isZero(); // all or nothing
    }

    @Test
    void onlyTheSuperAdmin() throws Exception {
        AuthClient auth = new AuthClient(mvc, json, otp);
        int n = SEQ.incrementAndGet() + 100;
        String mobile = "72" + String.format("%08d", n);
        mvc.perform(post("/api/v1/users").with(bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("name", "Admin " + n, "mobile", mobile, "email", "imp" + n + "@test.local",
                        "role", "ADMIN", "password", "password-" + n)))).andExpect(status().isCreated());
        String admin = auth.login(mobile, "password-" + n, "imp" + n + "@test.local");
        mvc.perform(get("/api/v1/imports/template.xlsx").with(bearer(admin))).andExpect(status().isForbidden());
        mvc.perform(multipart("/api/v1/imports/run").file(new MockMultipartFile("file", "x.xlsx", null, new byte[] {1}))
                .with(bearer(admin))).andExpect(status().isForbidden());
        mvc.perform(multipart("/api/v1/imports/check").file(new MockMultipartFile("file", "x.txt", null, "hello".getBytes()))
                .with(bearer(owner))).andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------------------------------ helpers

    private long count(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }

    private JsonNode upload(String path, byte[] file) throws Exception {
        return json.readTree(mvc.perform(multipart(path).file(new MockMultipartFile("file", "import.xlsx", null, file))
                .with(bearer(owner))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    /** A filled template: the real template's sheets and headers, with these rows (all as text). */
    private byte[] workbook(List<List<String>> books, List<List<String>> investors, List<List<String>> investments)
            throws Exception {
        byte[] template = mvc.perform(get("/api/v1/imports/template.xlsx").with(bearer(owner))).andReturn().getResponse()
                .getContentAsByteArray();
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(template)); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            fill(wb.getSheet("Cheque books"), books);
            fill(wb.getSheet("Investors"), investors);
            fill(wb.getSheet("Investments"), investments);
            wb.write(out);
            return out.toByteArray();
        }
    }

    private static void fill(Sheet s, List<List<String>> rows) {
        for (int i = 0; i < rows.size(); i++) {
            Row r = s.createRow(i + 1);
            for (int c = 0; c < rows.get(i).size(); c++) {
                r.createCell(c).setCellValue(rows.get(i).get(c));
            }
        }
    }
}
