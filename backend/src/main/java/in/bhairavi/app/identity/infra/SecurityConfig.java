package in.bhairavi.app.identity.infra;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import javax.crypto.SecretKey;

import jakarta.servlet.http.HttpServletResponse;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import in.bhairavi.app.shared.error.ErrorCodes;
import in.bhairavi.app.shared.error.Problems;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import tools.jackson.databind.json.JsonMapper;

/**
 * Stateless API security (TRD section 3): JWT access tokens (HS256, 15 min) checked on every request, and
 * {@code @PreAuthorize("hasAuthority('MODULE:ACTION')")} on every endpoint.
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
class SecurityConfig {

    static final String ISSUER = "bhairavi";

    static final String[] PUBLIC_PATHS = {
        "/api/health", "/api/health/**",
        "/api/docs", "/api/docs/**", "/api/swagger-ui/**",
        "/api/v1/auth/login", "/api/v1/auth/otp/verify", "/api/v1/auth/refresh", "/api/v1/auth/logout",
        "/api/v1/files/local/**", // signature-checked download links (dev storage only)
        "/error"
    };

    @Bean
    SecretKey jwtKey(IdentityProperties props, Environment env) {
        return JwtKeys.from(props.jwtSecret(), env.acceptsProfiles(Profiles.of("prod")));
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey jwtKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(jwtKey));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey jwtKey) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtKey).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(JwtValidators.createDefaultWithIssuer(ISSUER));
        return decoder;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, JsonMapper jsonMapper, JwtDecoder jwtDecoder,
            @Value("${bhairavi.web-origin:http://localhost:5173}") String webOrigin) throws Exception {
        http
            .csrf(csrf -> csrf.disable()) // bearer tokens; the web refresh cookie is SameSite=Strict and path-limited
            .cors(cors -> cors.configurationSource(cors(webOrigin)))
            .httpBasic(basic -> basic.disable())
            .formLogin(form -> form.disable())
            .logout(logout -> logout.disable())
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(PUBLIC_PATHS).permitAll()
                .anyRequest().authenticated())
            .oauth2ResourceServer(rs -> rs
                .jwt(jwt -> jwt.decoder(jwtDecoder).jwtAuthenticationConverter(new AuthUserJwtConverter()))
                .authenticationEntryPoint((req, res, e) -> write(res, jsonMapper, HttpStatus.UNAUTHORIZED,
                        ErrorCodes.UNAUTHENTICATED, "Please log in.")))
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((req, res, e) -> write(res, jsonMapper, HttpStatus.UNAUTHORIZED,
                        ErrorCodes.UNAUTHENTICATED, "Please log in."))
                .accessDeniedHandler((req, res, e) -> write(res, jsonMapper, HttpStatus.FORBIDDEN,
                        ErrorCodes.FORBIDDEN, "You do not have permission for this action.")));
        return http.build();
    }

    private static CorsConfigurationSource cors(String webOrigin) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(Arrays.stream(webOrigin.split(",")).map(String::trim).toList());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Device-Id", "X-Request-Id"));
        config.setExposedHeaders(List.of("X-Request-Id", "Location"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }

    private static void write(HttpServletResponse res, JsonMapper mapper, HttpStatus status, String code,
            String detail) throws IOException {
        ProblemDetail problem = Problems.of(status, code, detail);
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        mapper.writeValue(res.getOutputStream(), problem);
    }
}
