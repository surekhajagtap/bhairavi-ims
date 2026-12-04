package in.bhairavi.app.identity.infra;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/** Signs 15-minute access tokens carrying the user's permission codes and data scopes. */
@Component
public class AccessTokenIssuer {

    private final JwtEncoder encoder;
    private final IdentityProperties props;
    private final Clock clock;

    AccessTokenIssuer(JwtEncoder encoder, IdentityProperties props, Clock clock) {
        this.encoder = encoder;
        this.props = props;
        this.clock = clock;
    }

    public record Issued(String token, Instant expiresAt) {
    }

    public Issued issue(UUID userId, String name, String role, List<String> permissions, Map<String, String> scopes) {
        Instant now = clock.instant();
        Instant exp = now.plus(props.accessTokenTtl());
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(SecurityConfig.ISSUER)
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(exp)
                .id(UUID.randomUUID().toString())
                .claim(TokenClaims.NAME, name)
                .claim(TokenClaims.ROLE, role)
                .claim(TokenClaims.PERMISSIONS, permissions)
                .claim(TokenClaims.SCOPES, scopes)
                .build();
        String token = encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
        return new Issued(token, exp);
    }
}
