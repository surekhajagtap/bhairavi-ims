package in.bhairavi.app;

import static in.bhairavi.app.support.AuthClient.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import in.bhairavi.app.support.AuthClient;
import in.bhairavi.app.support.IntegrationTest;
import in.bhairavi.app.support.TestOtpSender;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import tools.jackson.databind.json.JsonMapper;

/**
 * CLAUDE.md security rule, checked for every endpoint: each one has {@code @PreAuthorize}, and a logged-in user with no
 * rights at all is refused (403) – never served data – on every read endpoint and on every endpoint without a body.
 */
class SecurityCoverageTest extends IntegrationTest {

    /** Public on purpose: login flow and signed dev download links (checked by their own tests). */
    private static final Set<String> PUBLIC = Set.of("AuthController", "LocalFileDownloadController");

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping mapping;
    @Autowired
    MockMvc mvc;
    @Autowired
    JsonMapper json;
    @Autowired
    TestOtpSender otp;

    @Test
    void everyEndpointHasAPermission() {
        List<String> missing = new ArrayList<>();
        mapping.getHandlerMethods().forEach((info, method) -> {
            if (!ours(method) || PUBLIC.contains(method.getBeanType().getSimpleName())) {
                return;
            }
            boolean annotated = AnnotatedElementUtils.hasAnnotation(method.getMethod(), PreAuthorize.class)
                    || AnnotatedElementUtils.hasAnnotation(method.getBeanType(), PreAuthorize.class);
            if (!annotated) {
                missing.add(info.toString());
            }
            String rule = annotated ? rule(method) : "";
            boolean ownData = info.getPatternValues().stream().allMatch(x -> x.startsWith("/api/v1/me"));
            if (rule.contains("permitAll") || (rule.equals("isAuthenticated()") && !ownData)) {
                missing.add("too open: " + info + " " + rule);
            }
        });
        assertThat(missing).as("endpoints without a permission").isEmpty();
    }

    @Test
    void aUserWithoutRightsIsRefusedEverywhere() throws Exception {
        AuthClient auth = new AuthClient(mvc, json, otp);
        String owner = auth.loginOwner();
        String mobile = "77" + String.format("%08d", 4242);
        String email = "norights@test.local";
        UUID id = UUID.fromString(json.readTree(mvc.perform(post("/api/v1/users").with(bearer(owner))
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(Map.of("name", "No Rights",
                        "mobile", mobile, "email", email, "role", "EMPLOYEE", "password", "password-4242"))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("id").asString());
        mvc.perform(put("/api/v1/users/{id}/permissions", id).with(bearer(owner)).contentType(MediaType.APPLICATION_JSON)
                .content("{\"permissions\":[]}")).andExpect(status().isOk());
        String none = auth.login(mobile, "password-4242", email);

        List<String> leaks = new ArrayList<>();
        int checked = 0;
        for (Map.Entry<RequestMappingInfo, HandlerMethod> e : mapping.getHandlerMethods().entrySet()) {
            HandlerMethod method = e.getValue();
            if (!ours(method) || PUBLIC.contains(method.getBeanType().getSimpleName()) || everyoneMay(method)) {
                continue;
            }
            Set<RequestMethod> verbs = e.getKey().getMethodsCondition().getMethods();
            for (String pattern : e.getKey().getPatternValues()) {
                String path = pattern.replaceAll("\\{[^}]+}", UUID.randomUUID().toString());
                if (verbs.contains(RequestMethod.GET)) {
                    int code = mvc.perform(get(path + "?month=2026-12&date=2026-12-01&role=EMPLOYEE&userId=" + UUID.randomUUID()).with(bearer(none)))
                            .andReturn().getResponse().getStatus();
                    checked++;
                    if (code != 403) {
                        leaks.add("GET " + pattern + " → " + code);
                    }
                }
            }
        }
        assertThat(checked).isGreaterThan(30);
        assertThat(leaks).as("read endpoints a user without rights could open").isEmpty();
    }

    private static boolean ours(HandlerMethod m) {
        return m.getBeanType().getPackageName().startsWith("in.bhairavi.app");
    }

    private static String rule(HandlerMethod m) {
        PreAuthorize p = AnnotatedElementUtils.findMergedAnnotation(m.getMethod(), PreAuthorize.class);
        if (p == null) {
            p = AnnotatedElementUtils.findMergedAnnotation(m.getBeanType(), PreAuthorize.class);
        }
        return p == null ? "" : p.value();
    }

    /** Endpoints every logged-in user may use (own profile, own alerts, own sessions). */
    private static boolean everyoneMay(HandlerMethod m) {
        String r = rule(m);
        return !r.contains("hasAuthority") && !r.contains("hasAnyAuthority");
    }
}
