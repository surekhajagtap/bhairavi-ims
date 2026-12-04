/**
 * Activity log (AUD-01..03). Append-only {@code audit_log}; written in the caller's transaction.
 * Search API for Super Admin (AUD-03) is added with identity in week 1 step 3.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Audit")
package in.bhairavi.app.audit;
