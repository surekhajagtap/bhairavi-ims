package in.bhairavi.app.identity.infra;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import in.bhairavi.app.shared.security.AuthUser;
import in.bhairavi.app.shared.security.DataScope;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/** Turns a verified access token into an {@link AuthUser} with one authority per permission code. */
class AuthUserJwtConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        List<String> perms = jwt.getClaimAsStringList(TokenClaims.PERMISSIONS);
        Map<String, Object> rawScopes = jwt.getClaimAsMap(TokenClaims.SCOPES);
        Map<String, DataScope> scopes = new HashMap<>();
        if (rawScopes != null) {
            rawScopes.forEach((k, v) -> scopes.put(k, DataScope.valueOf(String.valueOf(v))));
        }
        AuthUser user = new AuthUser(UUID.fromString(jwt.getSubject()), jwt.getClaimAsString(TokenClaims.NAME),
                jwt.getClaimAsString(TokenClaims.ROLE), perms == null ? Set.of() : Set.copyOf(perms), Map.copyOf(scopes));
        List<GrantedAuthority> authorities = user.permissions().stream()
                .<GrantedAuthority>map(SimpleGrantedAuthority::new).toList();
        return new AuthUserAuthentication(user, jwt, authorities);
    }

    static final class AuthUserAuthentication extends AbstractAuthenticationToken {

        private final AuthUser user;
        private final Jwt jwt;

        AuthUserAuthentication(AuthUser user, Jwt jwt, Collection<? extends GrantedAuthority> authorities) {
            super(authorities);
            this.user = user;
            this.jwt = jwt;
            setAuthenticated(true);
        }

        @Override
        public Object getCredentials() {
            return jwt;
        }

        @Override
        public Object getPrincipal() {
            return user;
        }

        @Override
        public String getName() {
            return user.userId().toString();
        }
    }
}
