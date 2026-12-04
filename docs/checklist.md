# Requirements checklist

Tracks every PRD requirement ID. Status: Pending, In progress, Done (code merged), Tested (automated tests for its acceptance criteria pass).
Update this file in the same commit as the work.

| ID | Requirement | P | Rel | Status | Tests / notes |
| --- | --- | --- | --- | --- | --- |
| AUTH-01 | Login with mobile/email + password; OTP on new device or outside office (OTP channel: e… | M | R1 | In progress | IdentityApiTest: password login by mobile/email, email OTP on new device, trusted devices. "Outside office" OTP trigger open (no definition yet) |
| AUTH-02 | Roles: Super Admin, Admin, Manager, Employee; per-user menu rights (view/add/edit/delet… | M | R1 | Tested | IdentityApiTest + PermissionCatalogTest; permission list in docs/permissions.md awaiting owner OK |
| AUTH-03 | Bulk apply menu rights to selected users | S | R1 | Tested | IdentityApiTest.bulkApplySetsTheSameRightsForSeveralUsers |
| AUTH-04 | Session timeout after 30 min idle (web); refresh token on mobile | M | R1 | In progress | Server: 15-min JWT, rotating refresh, 30-min web idle timeout (IdentityApiTest). Web: idle logout after 30 min without input, token refresh while active (web idle.test.tsx, client.test.ts). Mobile in step 6 |
| AUTH-05 | Super Admin can deactivate a user; deactivated users cannot log in | M | R1 | Tested | IdentityApiTest.deactivatedUserCannotLogInOrRefresh |
| INVR-01 | Create investor: name (EN + MR), mobile, email, address, DOB, wedding anniversary, Aadh… | M | R1 | Pending | |
| INVR-02 | Duplicate warning on mobile or PAN | M | R1 | Pending | |
| INVR-03 | Upload documents (PDF/JPG/PNG, max 5 MB each) tagged by type; keep versions | M | R1 | Pending | |
| INVR-04 | Consent captured with on-screen signature (DPDP) | M | R2 | Pending | |
| INVR-05 | Aadhaar stored encrypted, shown masked (XXXX XXXX 8020) except to Admin / Super Admin | M | R1 | Pending | |
| INVR-06 | Investor profile shows all investments, payouts, cheques, documents, history | M | R1 | Pending | |
| INVT-01 | Create investment: date, amount, mode (cash/cheque/UPI/NEFT), type (Monthly return / Fi… | M | R1 | Pending | |
| INVT-02 | Auto-calculate payout per period, payout schedule and maturity amount (simple interest)… | M | R1 | Pending | |
| INVT-03 | Only Admin / Super Admin can override a calculated amount; old and new value logged | M | R1 | Pending | |
| INVT-04 | Ref. No. auto: MOIN###/YYYY (monthly) and FTIN###/YYYY (fixed); restarts each calendar… | M | R1 | Pending | |
| INVT-05 | Pick security cheque from available cheques; cheque locked on save | M | R1 | Pending | |
| INVT-06 | Investment note PDF in the client's format: header, logo, English details, Marathi clau… | M | R1 | Pending | |
| INVT-07 | Note is also the receipt; print, download, WhatsApp share (device share sheet) | M | R1 | Pending | |
| INVT-08 | Statuses: Draft, Pending approval, Active, Notice given, Matured, Cancelled; remark man… | M | R1/R2 | Pending | |
| INVT-09 | Withdrawal notice: record notice date; closing date = notice + notice days | S | R2 | Pending | |
| PAY-01 | Payout schedule rows generated per investment (due date, amount, status) | M | R1 | Pending | |
| PAY-02 | Mark payout Paid with date, mode, reference (UTR/cheque) | M | R1 | Pending | |
| PAY-03 | Payout list: due today, this week, this month, overdue | M | R1 | Pending | |
| PAY-04 | Reminder 2 days before due (lead time configurable) to creator and Admin; overdue escal… | M | R1 | Pending | |
| PAY-05 | Maturity reminder 2 days before and on the day | M | R1 | Pending | |
| CHQ-01 | Bank accounts: bank, branch, account no., IFSC, active flag | M | R1 | Pending | |
| CHQ-02 | Cheque book: first and last number; one row per leaf generated | M | R1 | Pending | |
| CHQ-03 | Issue leaf: purpose (investment security, loan PDC, loan closure, other), cheque date o… | M | R1 | Pending | |
| CHQ-04 | A leaf can be issued only once (database-enforced) | M | R1 | Pending | |
| CHQ-05 | Statuses: Available, Issued, Stop required, Stopped, Not present, Returned, Cancelled;… | M | R1 | Pending | |
| CHQ-06 | Return on cancellation or maturity with mandatory remark saved on cheque and investment | M | R2 | Pending | |
| CHQ-07 | Excel export in client format: block per book titled with range; columns Cheque Date, C… | M | R1 | Pending | |
| CHQ-08 | Low-leaves warning (fewer than 5) | S | R1 | Pending | |
| APR-01 | Generic approval request: entity, action, before/after values, maker, checker, status,… | M | R2 | Pending | |
| APR-02 | Actions needing approval (configurable): new investment before note print, return overr… | M | R2 | Pending | |
| APR-03 | Checker sees diff; approve / reject with reason; wallet: partial approve and flag | M | R2 | Pending | |
| APR-04 | Approvals inbox with count; maker's "My requests" | M | R2 | Pending | |
| AUD-01 | Log every create, update, delete, approval, login, export and view of sensitive data: w… | M | R1 | In progress | Entity create/update/delete and explicit actions done (FileApiTest, AuditLogAppendOnlyTest); login/export/view hooks come with their modules |
| AUD-02 | Append-only; no edit or delete by anyone | M | R1 | Tested | AuditLogAppendOnlyTest (DB role + trigger) |
| AUD-03 | Super Admin only; search by date, user, entity, action | M | R1 | Tested | IdentityApiTest.superAdminSearchesTheActivityLog |
| EMP-01 | Super Admin creates employee: name, photo, mobile, email, role, reportsTo, joining date… | M | R1 | Pending | |
| EMP-02 | Employee home: own details, salary, today's work | M | R1 | Pending | |
| EMP-03 | Admin list of employees with salary | M | R1 | Pending | |
| TASK-01 | Assign to-do: title, details, assignees (one or many), priority, TAT (hours) or due dat… | M | R1 | Pending | |
| TASK-02 | Who can assign: Super Admin and Admin to anyone, Manager to team; self to-dos by anyone | M | R1 | Pending | |
| TASK-03 | Status: To do, In progress, Done (remark / photo), Can't do (reason); assigner Accepts… | M | R1 | Pending | |
| TASK-04 | On hold pauses TAT after assigner agrees | S | R2 | Pending | |
| TASK-05 | TAT counted in working minutes (office hours, excluding holidays and weekly off); defau… | M | R1 | Pending | |
| TASK-06 | Colour: green within TAT, amber at 80% (notify assignee), red on breach (notify assigne… | M | R1 | Pending | |
| TASK-07 | Recurring to-dos: daily, weekly, monthly | S | R2 | Pending | |
| TASK-08 | Auto to-dos from events (payout due, maturity, birthday/anniversary, follow-up, approva… | M | R1/R2 | Pending | |
| TASK-09 | Unfinished work rolls to next day as overdue | M | R1 | Pending | |
| TASK-10 | Work board and monthly TAT report (% on time, average time, breaches) per person incl.… | M | R2 | Pending | |
| ATT-01 | Super Admin sets office location (lat/long + radius), office in/out time, grace minutes… | M | R1 | In progress | Settings API done and tested (SettingsApiTest); used by attendance in week 4 |
| ATT-02 | Android: Log in to office with GPS; outside radius rejected | M | R1 | Pending | |
| ATT-03 | After office time + grace: marked Late; reason mandatory | M | R1 | Pending | |
| ATT-04 | Outside-office to-do for the day allows login from that place; location and task stored | M | R1 | Pending | |
| ATT-05 | Log off with location; hours worked calculated | M | R1 | Pending | |
| ATT-06 | Mock-location detection; flagged records for Admin review | S | R2 | Pending | |
| ATT-07 | Mandatory for all roles except Super Admin; monthly report | M | R1 | Pending | |
| LV-01 | Apply leave: from, to, reason (no types or balances) | M | R2 | Pending | |
| LV-02 | Manager, Admin or Super Admin approves / rejects; first action wins; employee notified | M | R2 | Pending | |
| LV-03 | Holiday list maintained by Super Admin; leave and holidays excluded from absence and TAT | M | R1 | In progress | Holiday list API done and tested; exclusion from absence/TAT comes with attendance and tasks |
| VIS-01 | Visitor entry: name, mobile, address, purpose, met with, amount discussed, remarks, pho… | M | R2 | Pending | |
| VIS-02 | Follow-up date and owner creates to-do; outcome recorded | M | R2 | Pending | |
| VIS-03 | Convert visitor to investor (prefill) | M | R2 | Pending | |
| VIS-04 | Repeat visit history by mobile | S | R2 | Pending | |
| WAL-01 | Expense books (office, per employee, per purpose); entries Cash In / Cash Out with amou… | M | R2 | Pending | |
| WAL-02 | Wallet per employee; limits per payment, per day, per month | M | R2 | Pending | |
| WAL-03 | Money request by employee; Super Admin approves and records top-up (amount, mode, refer… | M | R2 | Pending | |
| WAL-04 | Expense entry on mobile: amount, category, payee, UPI ref, bill photo (mandatory), GPS | M | R2 | Pending | |
| WAL-05 | Approval above limit: approve, partial approve, flag, reject; one or two levels | M | R2 | Pending | |
| WAL-06 | Pause / unpause wallet | M | R2 | Pending | |
| WAL-07 | Approved expenses post to bill book | M | R3 | Pending | |
| WAL-08 | Import books from current expense app Excel export (entries, categories, parties, openi… | M | R2 | Pending | |
| WAL-09 | Live Scan & Pay via payout API (RazorpayX / Cashfree) from firm account | S | Later | Pending | |
| ACC-01 | Upload bank statement (PDF / Excel) per bank account; AI extracts lines (date, narratio… | M | R3 | Pending | |
| ACC-02 | Preview and correct before save; skip duplicates; keep original file | M | R3 | Pending | |
| ACC-03 | Bill book: bank lines, cash entries, invoices, purchase bills, wallet expenses | M | R3 | Pending | |
| ACC-04 | Search: date range, credit / debit / both, type, bank, amount range, text | M | R3 | Pending | |
| ACC-05 | Auto-match debit to issued cheque or due payout; mark payout Paid on confirm | S | R3 | Pending | |
| ACC-06 | Ledger mapping and Tally XML export (vouchers); Excel / PDF export | M | R3 | Pending | |
| GST-01 | Masters: firm GSTIN, state, bank, UPI, logo, stamp, signature, terms; items/services wi… | M | R3 | Pending | |
| GST-02 | Quotation: number QT/YYYY-YY/NNN, lines, discount, totals, validity, status, revisions | M | R3 | Pending | |
| GST-03 | Convert accepted quotation to invoice (editable copy, linked both ways) | M | R3 | Pending | |
| GST-04 | Tax invoice: gap-free number INV/YYYY-YY/NNN per financial year; CGST+SGST if place of… | M | R3 | Pending | |
| GST-05 | Issued invoice cannot be edited or deleted; credit note CN/YYYY-YY/NNN | M | R3 | Pending | |
| GST-06 | Payment status and outstanding list; posts to bill book and Tally export; monthly GST s… | M | R3 | Pending | |
| NTF-01 | Channels: in-app bell, Android push, desktop browser pop-up, email; tap opens the item | M | R1 | Pending | |
| NTF-02 | Events and recipients as in the Scope document (payout, maturity, notice, birthday, ann… | M | R1–R3 | Pending | |
| NTF-03 | Super Admin sets lead time, morning time, email events; users set sound and channels; c… | M | R1 | In progress | Alert lead days and morning time settable (SettingsApiTest); user channel prefs in week 3 |
| NTF-04 | No messages to investors | M | R1 | Pending | |
| AI-01 | Bank statement extraction with Claude; result is a draft for human review | M | R3 | Pending | |
| AI-02 | Mask Aadhaar, PAN, full account numbers before sending | M | R3 | Pending | |
| AI-03 | Daily request cap and monthly spend cap; every call logged with tokens and cost | M | R3 | Pending | |
| AI-04 | Add-on: bill photo reading, ledger suggestion, Q&A (read-only), anomaly warnings | S | Later | Pending | |
| NFR-01 | Performance: List and detail screens under 1.5 s; PDF note generated under 5 s; 10 concurrent users… | M | All | Pending | |
| NFR-02 | Availability: 24/7; planned maintenance at night; 99.5% monthly uptime target | M | All | Pending | |
| NFR-03 | Security: HTTPS only; JWT access tokens (15 min) + refresh tokens; BCrypt passwords; OTP for new… | M | All | Pending | |
| NFR-04 | Privacy: Aadhaar, PAN, bank account numbers encrypted at rest (AES-256-GCM); masked in UI, PDFs,… | M | All | Pending | |
| NFR-05 | Audit: Append-only activity log; money values never hard-deleted (soft delete or reversal entr… | M | All | Pending | |
| NFR-06 | Backup: Daily database dump and file sync to S3; 30-day retention; restore tested monthly | M | All | Pending | |
| NFR-07 | Language: Screens in English; notes and templates in Marathi (Unicode Devanagari) with correct co… | M | All | Pending | |
| NFR-08 | Devices: Web: latest Chrome / Edge on desktop, 1366 px and up; Android 10+ phones | M | All | Pending | |
| NFR-09 | Time and money: All times stored UTC, shown IST; money stored as integer paise (BIGINT); dates as DATE | M | All | Pending | |
| NFR-10 | Maintainability: Modular monolith; 70% service-layer test coverage on calculation, numbering, TAT and wa… | M | All | Pending | |
| NFR-11 | Cost: Running cost under ₹4,500/month (server + AI) | M | All | Pending | |

## Acceptance criteria (PRD section 6)

Each must have an automated test before its release.

| Criterion | Release | Test | Status |
| --- | --- | --- | --- |
| Investment note (₹10,00,000 @ 2%/month, payout day 6) | R1 | | Pending |
| Fixed term (₹5,00,000, 42 months → ₹10,00,000) | R1 | | Pending |
| Ref. No. concurrency (no skip, no repeat) | R1 | | Pending |
| Cheque lock (concurrent issue fails) | R1 | | Pending |
| Payout reminder (due 6 Jan → alerts 4 Jan) | R1 | | Pending |
| Attendance (radius + late) | R1 | | Pending |
| TAT (4 h from 5:30 pm → next working day) | R1 | | Pending |
| Audit (return edit logged, no delete API) | R1 | | Pending |

## Foundation tasks (not PRD IDs)

| Task | Status |
| --- | --- |
| Week 1 step 1: repo scaffolding, dev services, CI | Done |
| Week 1 step 2: backend skeleton (shared, V001, audit, files, OpenAPI, health) | Done – 40 tests |
| Week 1 step 3: identity (AUTH-01..05, AUD-03) | Done – 68 backend tests |
| Week 1 step 4: settings (firm, office, alert times, holidays) | Done – 76 backend tests |
| Week 1 step 5: web shell | Done – 34 web tests; live check: owner login + OTP, create employee, limit rights, employee sees only Home + Investors, activity log |
