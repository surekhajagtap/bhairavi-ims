package in.bhairavi.app.shared.security;

import java.io.IOException;

import jakarta.servlet.http.HttpServletResponse;

import in.bhairavi.app.shared.error.ErrorCodes;
import in.bhairavi.app.shared.error.Problems;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import tools.jackson.databind.json.JsonMapper;

/**
 * Stateless API security. Every endpoint additionally carries {@code @PreAuthorize("hasAuthority('MODULE:ACTION')")}.
 * Token authentication (JWT) is added by the identity module in week 1 step 3; until then only the public
 * paths below are reachable.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class SecurityConfig {

    static final String[] PUBLIC_PATHS = {
        "/api/health", "/api/health/**",
        "/api/docs", "/api/docs/**", "/api/swagger-ui/**",
        "/api/v1/files/local/**", // signature-checked download links (dev storage only)
        "/error"
    };

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, JsonMapper jsonMapper) throws Exception {
        http
            .csrf(csrf -> csrf.disable()) // bearer tokens only, no cookies used for auth yet
            .httpBasic(basic -> basic.disable())
            .formLogin(form -> form.disable())
            .logout(logout -> logout.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(PUBLIC_PATHS).permitAll()
                .anyRequest().authenticated())
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((req, res, e) -> write(res, jsonMapper, HttpStatus.UNAUTHORIZED,
                        ErrorCodes.UNAUTHENTICATED, "Please log in."))
                .accessDeniedHandler((req, res, e) -> write(res, jsonMapper, HttpStatus.FORBIDDEN,
                        ErrorCodes.FORBIDDEN, "You do not have permission for this action.")));
        return http.build();
    }

    private static void write(HttpServletResponse res, JsonMapper mapper, HttpStatus status, String code,
            String detail) throws IOException {
        ProblemDetail problem = Problems.of(status, code, detail);
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        mapper.writeValue(res.getOutputStream(), problem);
    }
}
