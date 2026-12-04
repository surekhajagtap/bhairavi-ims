package in.bhairavi.app.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

import in.bhairavi.app.files.domain.StoredFile;
import in.bhairavi.app.files.infra.StoredFileRepository;
import in.bhairavi.app.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

class FileApiTest extends IntegrationTest {

    static final byte[] PDF = "%PDF-1.7\n1 0 obj<<>>endobj\n%%EOF".getBytes(StandardCharsets.US_ASCII);
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    StoredFileRepository repository;
    @Autowired
    TransactionTemplate tx;

    @Test
    @WithMockUser(authorities = "FILE:UPLOAD")
    void uploadsAPdfAndAuditsIt() throws Exception {
        MvcResult result = mvc.perform(multipart("/api/v1/files").file(pdf("pan card.pdf")))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.mime").value("application/pdf"))
                .andExpect(jsonPath("$.fileName").value("pan card.pdf"))
                .andExpect(jsonPath("$.docVersion").value(1))
                .andReturn();
        UUID id = idOf(result);

        Map<String, Object> audit = jdbc.queryForMap(
                "select action, entity_type, before_json, after_json::text as after from audit_log where entity_id = ?",
                id);
        assertThat(audit).containsEntry("action", "CREATE").containsEntry("entity_type", "FILE");
        assertThat(audit.get("before_json")).isNull();
        assertThat((String) audit.get("after")).contains("pan card.pdf");
    }

    @Test
    @WithMockUser(authorities = "FILE:UPLOAD")
    void keepsVersionsPerEntityAndDocumentType() throws Exception {
        UUID investorId = UUID.randomUUID();
        for (int expected = 1; expected <= 2; expected++) {
            mvc.perform(multipart("/api/v1/files").file(pdf("aadhaar.pdf"))
                            .param("entityType", "INVESTOR").param("entityId", investorId.toString())
                            .param("docType", "AADHAAR"))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.docVersion").value(expected));
        }
        mvc.perform(multipart("/api/v1/files").file(png("photo.png"))
                        .param("entityType", "INVESTOR").param("entityId", investorId.toString())
                        .param("docType", "PHOTO"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mime").value("image/png"))
                .andExpect(jsonPath("$.docVersion").value(1));
    }

    @Test
    @WithMockUser(authorities = "FILE:UPLOAD")
    void rejectsTypesOtherThanPdfJpgPngByContent() throws Exception {
        // A text file renamed to .pdf with a PDF content type is still rejected.
        MockMultipartFile fake = new MockMultipartFile("file", "x.pdf", "application/pdf",
                "hello".getBytes(StandardCharsets.US_ASCII));
        mvc.perform(multipart("/api/v1/files").file(fake))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.code").value("FILE_TYPE_NOT_ALLOWED"));
    }

    @Test
    @WithMockUser(authorities = "FILE:UPLOAD")
    void rejectsFilesOver5Mb() throws Exception {
        byte[] big = Arrays.copyOf(PDF, 5 * 1024 * 1024 + 1);
        mvc.perform(multipart("/api/v1/files").file(new MockMultipartFile("file", "big.pdf", "application/pdf", big)))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));
    }

    @Test
    @WithMockUser(authorities = "FILE:UPLOAD")
    void rejectsPartialEntityLink() throws Exception {
        mvc.perform(multipart("/api/v1/files").file(pdf("a.pdf")).param("entityType", "INVESTOR"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FILE_LINK_INCOMPLETE"));
    }

    @Test
    @WithMockUser(authorities = "FILE:VIEW")
    void uploadWithoutPermissionIsForbidden() throws Exception {
        mvc.perform(multipart("/api/v1/files").file(pdf("a.pdf")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @WithMockUser(authorities = "FILE:UPLOAD")
    void linkWithoutViewPermissionIsForbidden() throws Exception {
        mvc.perform(get("/api/v1/files/{id}/url", UUID.randomUUID()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void anonymousRequestsAreUnauthenticated() throws Exception {
        mvc.perform(multipart("/api/v1/files").file(pdf("a.pdf")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    @WithMockUser(authorities = "FILE:VIEW")
    void unknownFileIsNotFound() throws Exception {
        mvc.perform(get("/api/v1/files/{id}/url", UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FILE_NOT_FOUND"));
    }

    @Test
    @WithMockUser(authorities = {"FILE:UPLOAD", "FILE:VIEW"})
    void signedLinkDownloadsTheFileAndRejectsTampering() throws Exception {
        UUID id = idOf(mvc.perform(multipart("/api/v1/files").file(pdf("note.pdf"))).andReturn());

        String url = json.readTree(mvc.perform(get("/api/v1/files/{id}/url", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresAt").exists())
                .andReturn().getResponse().getContentAsString()).get("url").asString();

        mvc.perform(get(url).with(r -> {
                    r.setUserPrincipal(null);
                    return r;
                }))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(content().bytes(PDF));

        String tampered = url.replaceAll("sig=[0-9a-f]", "sig=x");
        mvc.perform(get(tampered))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FILE_LINK_INVALID"));
    }

    @Test
    @WithMockUser(authorities = "FILE:UPLOAD")
    void softDeleteIsAuditedWithBeforeAndAfter() throws Exception {
        UUID id = idOf(mvc.perform(multipart("/api/v1/files").file(pdf("old.pdf"))).andReturn());

        tx.executeWithoutResult(s -> {
            StoredFile f = repository.findById(id).orElseThrow();
            f.markDeleted(java.time.Instant.now());
        });

        Map<String, Object> row = jdbc.queryForMap("""
                select action, before_json->>'deletedAt' as before_deleted, after_json->>'deletedAt' as after_deleted
                from audit_log where entity_id = ? and action <> 'CREATE'
                """, id);
        assertThat(row.get("action")).isEqualTo("DELETE");
        assertThat(row.get("before_deleted")).isNull();
        assertThat(row.get("after_deleted")).isNotNull();
    }

    private UUID idOf(MvcResult result) throws Exception {
        return UUID.fromString(json.readTree(result.getResponse().getContentAsString()).get("id").asString());
    }

    private static MockMultipartFile pdf(String name) {
        return new MockMultipartFile("file", name, "application/pdf", PDF);
    }

    private static MockMultipartFile png(String name) {
        return new MockMultipartFile("file", name, "image/png", PNG);
    }
}
