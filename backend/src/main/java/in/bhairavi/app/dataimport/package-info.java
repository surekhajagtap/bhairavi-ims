/**
 * Excel import of the firm's existing records before go-live (Phase 4 Step 6): cheque books, investors and running
 * investments with their paper Ref. Nos. A check run shows every problem per row; the import saves all rows or none.
 * Super Admin only (IMPORT:RUN). Uses each module's facade, so the same checks apply as on the screens.
 */
@org.springframework.modulith.ApplicationModule(displayName = "Data import")
package in.bhairavi.app.dataimport;
