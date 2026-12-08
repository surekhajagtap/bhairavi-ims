package in.bhairavi.app.investor.domain;

/**
 * A nominee of an investor (INVR-01). Fields are a working default awaiting owner confirmation:
 * name, relation, mobile (optional), share in percent.
 */
public record Nominee(String name, String relation, String mobile, int sharePercent) {
}
