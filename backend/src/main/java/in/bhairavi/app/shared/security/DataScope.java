package in.bhairavi.app.shared.security;

/** Which records a permission covers: the user's own, their team's (reportsTo), or all (PRD section 2). */
public enum DataScope {
    OWN, TEAM, ALL;

    public boolean covers(DataScope other) {
        return this.ordinal() >= other.ordinal();
    }
}
