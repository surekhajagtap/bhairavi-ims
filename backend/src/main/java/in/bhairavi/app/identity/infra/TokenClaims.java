package in.bhairavi.app.identity.infra;

/** Claim names in the access token. */
public final class TokenClaims {

    public static final String NAME = "name";
    public static final String ROLE = "role";
    public static final String PERMISSIONS = "perms";
    public static final String SCOPES = "scopes";

    private TokenClaims() {
    }
}
