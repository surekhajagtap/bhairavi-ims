# Bhairavi Investor's Management App – Product Requirements (PRD)

Version 1.0 · 4 Dec 2026 · Owner: Surekha Jagtap

## 1. Product overview

A single-firm business system for Bhairavi Investor's that replaces paper investment notes, the Excel cheque register and the current expense app, and adds staff attendance, work tracking and accounts – web for the office, Android for employees, live in three releases by 15 February 2027.

**Problem today**

- Investment notes are typed in Word; Ref. No., return amounts and Marathi text are manual and error-prone.
- Payout and maturity dates are tracked by memory; missed or late payouts are a business risk.
- Cheques issued to investors and for loans are tracked in Excel, with no lock against reuse.
- No record of staff attendance, daily work or turnaround time; petty expenses are in a separate paid app.
- Bank statements, cash entries and invoices are not in one searchable place, and Tally entry is manual.

**Goals and success measures**

| Goal | Measure | Target (3 months after go-live) |
| --- | --- | --- |
| No missed payouts | Payouts marked Paid on or before due date | 100% |
| Faster onboarding | Time to create investor + investment + printed note | under 10 minutes |
| Correct notes | Notes needing manual correction after print | 0 |
| Cheque control | Cheques issued twice | 0 |
| Staff discipline | Attendance marked through app | 100% of working days |
| Work on time | To-dos finished within TAT | 80% or more |
| One expense system | Old expense app retired | Yes, after 4 weeks parallel run |

**Releases**

| Release | Go-live | Scope |
| --- | --- | --- |
| R1 | 1 Jan 2027 | Auth, roles, menu rights, audit log; employees with salary; investors and investments; return calculation; Ref. No.; investment note PDF (EN + MR); payout reminders; cheque register and export; to-do with TAT; alerts (in-app, push, desktop, email); Android app: login, attendance, today's work |
| R2 | 20 Jan 2027 | Approvals (maker-checker); cheque return; withdrawal notice; leave and holidays; visitors and follow-ups; on-screen signature; wallet and expense books; import from current expense app; dashboard; Android: leave, wallet, expenses |
| R3 | 15 Feb 2027 | Bank statement upload with AI reading; bill book; Tally export; GST invoices, quotations, credit notes; reports |
| Later | After R3 | Live UPI Scan & Pay; AI assistant add-on; offline sync; remote-access hardening |

## 2. Users, roles and permissions

Four roles, about 10 users; the role sets the maximum access and per-user menu rights narrow it.

| Role | Who | Count now |
| --- | --- | --- |
| Super Admin | Owner (Daulat Shewale) | 1 |
| Admin | Office head | 1 |
| Manager | Team lead (role ready, none yet) | 0 |
| Employee | Office staff | 3 (up to \~10) |

| Capability | Employee | Manager | Admin | Super Admin |
| --- | --- | --- | --- | --- |
| Create investor / investment | If granted | Yes | Yes | Yes |
| Edit calculated return | No | No | Yes | Yes |
| Approve (checker) | No | Team items | Employee and Manager items | All, incl. Admin items |
| See investments | Own | Own + team | All | All |
| Bank accounts, cheque books | No | No | Yes | Yes |
| Add employees, set menu rights | No | No | If granted | Yes |
| Assign to-dos | No | Team | All | All |
| Approve leave | No | Team | Yes | Yes |
| Office location, timings, holidays, alert settings | No | No | No | Yes |
| Attendance required | Yes | Yes | Yes | No |
| Wallet: spend / request money | Yes | Yes | Yes | No |
| Wallet: top up, set limits, pause | No | Pause team | No | Yes |
| Activity log | No | No | No | Yes |
| Accounts, invoices | If granted | If granted | Yes | Yes |

**Rules**

- Menu rights: new user gets all menus allowed by role, ticked by default; Super Admin (or Admin if granted) unticks; bulk apply to several users.
- A maker can never approve their own entry.
- Manager's team = employees whose `reportsTo` is that manager.

## 3. Functional requirements – core

Each requirement has an ID used in code, tickets and tests. Priority: M = must, S = should.

### 3.1 Authentication and access (AUTH)

| ID | Requirement | P | Rel |
| --- | --- | --- | --- |
| AUTH-01 | Login with mobile/email + password; OTP on new device or outside office (OTP channel: email in R1) | M | R1 |
| AUTH-02 | Roles: Super Admin, Admin, Manager, Employee; per-user menu rights (view/add/edit/delete) defaulting to all allowed by role | M | R1 |
| AUTH-03 | Bulk apply menu rights to selected users | S | R1 |
| AUTH-04 | Session timeout after 30 min idle (web); refresh token on mobile | M | R1 |
| AUTH-05 | Super Admin can deactivate a user; deactivated users cannot log in | M | R1 |

### 3.2 Investors (INVR)

| ID | Requirement | P | Rel |
| --- | --- | --- | --- |
| INVR-01 | Create investor: name (EN + MR), mobile, email, address, DOB, wedding anniversary, Aadhaar, PAN, payout bank / UPI, nominee, photo | M | R1 |
| INVR-02 | Duplicate warning on mobile or PAN | M | R1 |
| INVR-03 | Upload documents (PDF/JPG/PNG, max 5 MB each) tagged by type; keep versions | M | R1 |
| INVR-04 | Consent captured with on-screen signature (DPDP) | M | R2 |
| INVR-05 | Aadhaar stored encrypted, shown masked (XXXX XXXX 8020) except to Admin / Super Admin | M | R1 |
| INVR-06 | Investor profile shows all investments, payouts, cheques, documents, history | M | R1 |

### 3.3 Investments and investment note (INVT)

| ID | Requirement | P | Rel |
| --- | --- | --- | --- |
| INVT-01 | Create investment: date, amount, mode (cash/cheque/UPI/NEFT), type (Monthly return / Fixed term), rate + basis (per month / per year), payout frequency (monthly, quarterly, yearly, 2-yearly, custom N days/months), payout day, payout mode, tenure (open with notice days / fixed months) | M | R1 |
| INVT-02 | Auto-calculate payout per period, payout schedule and maturity amount (simple interest); fixed term may take a direct maturity amount | M | R1 |
| INVT-03 | Only Admin / Super Admin can override a calculated amount; old and new value logged | M | R1 |
| INVT-04 | Ref. No. auto: MOIN###/YYYY (monthly) and FTIN###/YYYY (fixed); restarts each calendar year; starting number configurable; never reused | M | R1 |
| INVT-05 | Pick security cheque from available cheques; cheque locked on save | M | R1 |
| INVT-06 | Investment note PDF in the client's format: header, logo, English details, Marathi clauses from editable templates, amount in words (EN + MR), Marathi or English digits option, masked Aadhaar, stored signature and stamp | M | R1 |
| INVT-07 | Note is also the receipt; print, download, WhatsApp share (device share sheet) | M | R1 |
| INVT-08 | Statuses: Draft, Pending approval, Active, Notice given, Matured, Cancelled; remark mandatory on cancel and maturity | M | R1/R2 |
| INVT-09 | Withdrawal notice: record notice date; closing date = notice + notice days | S | R2 |

### 3.4 Payouts (PAY)

| ID | Requirement | P | Rel |
| --- | --- | --- | --- |
| PAY-01 | Payout schedule rows generated per investment (due date, amount, status) | M | R1 |
| PAY-02 | Mark payout Paid with date, mode, reference (UTR/cheque) | M | R1 |
| PAY-03 | Payout list: due today, this week, this month, overdue | M | R1 |
| PAY-04 | Reminder 2 days before due (lead time configurable) to creator and Admin; overdue escalation at end of due day | M | R1 |
| PAY-05 | Maturity reminder 2 days before and on the day | M | R1 |

### 3.5 Cheque register (CHQ)

| ID | Requirement | P | Rel |
| --- | --- | --- | --- |
| CHQ-01 | Bank accounts: bank, branch, account no., IFSC, active flag | M | R1 |
| CHQ-02 | Cheque book: first and last number; one row per leaf generated | M | R1 |
| CHQ-03 | Issue leaf: purpose (investment security, loan PDC, loan closure, other), cheque date or BLANK, maturity date or BLANK, issued to, amount, remark | M | R1 |
| CHQ-04 | A leaf can be issued only once (database-enforced) | M | R1 |
| CHQ-05 | Statuses: Available, Issued, Stop required, Stopped, Not present, Returned, Cancelled; green / red colouring | M | R1 |
| CHQ-06 | Return on cancellation or maturity with mandatory remark saved on cheque and investment | M | R2 |
| CHQ-07 | Excel export in client format: block per book titled with range; columns Cheque Date, Chq Maturity Date, Cheque No., Cheque Issue To, Amount, Remark | M | R1 |
| CHQ-08 | Low-leaves warning (fewer than 5) | S | R1 |

### 3.6 Approvals – maker-checker (APR)

| ID | Requirement | P | Rel |
| --- | --- | --- | --- |
| APR-01 | Generic approval request: entity, action, before/after values, maker, checker, status, reason | M | R2 |
| APR-02 | Actions needing approval (configurable): new investment before note print, return override, investor bank/PAN/Aadhaar change, cancellation, cheque return, wallet payment above limit, money request, credit note, any delete | M | R2 |
| APR-03 | Checker sees diff; approve / reject with reason; wallet: partial approve and flag | M | R2 |
| APR-04 | Approvals inbox with count; maker's "My requests" | M | R2 |

### 3.7 Activity log (AUD)

| ID | Requirement | P | Rel |
| --- | --- | --- | --- |
| AUD-01 | Log every create, update, delete, approval, login, export and view of sensitive data: who, when, IP/device, entity, before/after | M | R1 |
| AUD-02 | Append-only; no edit or delete by anyone | M | R1 |
| AUD-03 | Super Admin only; search by date, user, entity, action | M | R1 |

## 4. Functional requirements – people, money and accounts

### 4.1 Employees (EMP)

| ID | Requirement | P | Rel |
| --- | --- | --- | --- |
| EMP-01 | Super Admin creates employee: name, photo, mobile, email, role, reportsTo, joining date, salary, documents, login | M | R1 |
| EMP-02 | Employee home: own details, salary, today's work | M | R1 |
| EMP-03 | Admin list of employees with salary | M | R1 |

### 4.2 To-do list with TAT (TASK)

| ID | Requirement | P | Rel |
| --- | --- | --- | --- |
| TASK-01 | Assign to-do: title, details, assignees (one or many), priority, TAT (hours) or due date-time, type office / outside office, linked entity, attachments, checklist | M | R1 |
| TASK-02 | Who can assign: Super Admin and Admin to anyone, Manager to team; self to-dos by anyone | M | R1 |
| TASK-03 | Status: To do, In progress, Done (remark / photo), Can't do (reason); assigner Accepts or Reopens | M | R1 |
| TASK-04 | On hold pauses TAT after assigner agrees | S | R2 |
| TASK-05 | TAT counted in working minutes (office hours, excluding holidays and weekly off); default TAT per task type | M | R1 |
| TASK-06 | Colour: green within TAT, amber at 80% (notify assignee), red on breach (notify assigner, then Super Admin) | M | R1 |
| TASK-07 | Recurring to-dos: daily, weekly, monthly | S | R2 |
| TASK-08 | Auto to-dos from events (payout due, maturity, birthday/anniversary, follow-up, approval waiting, money request), closed automatically when done | M | R1/R2 |
| TASK-09 | Unfinished work rolls to next day as overdue | M | R1 |
| TASK-10 | Work board and monthly TAT report (% on time, average time, breaches) per person incl. Admin | M | R2 |

### 4.3 Attendance (ATT)

| ID | Requirement | P | Rel |
| --- | --- | --- | --- |
| ATT-01 | Super Admin sets office location (lat/long + radius), office in/out time, grace minutes, weekly off | M | R1 |
| ATT-02 | Android: Log in to office with GPS; outside radius rejected | M | R1 |
| ATT-03 | After office time + grace: marked Late; reason mandatory | M | R1 |
| ATT-04 | Outside-office to-do for the day allows login from that place; location and task stored | M | R1 |
| ATT-05 | Log off with location; hours worked calculated | M | R1 |
| ATT-06 | Mock-location detection; flagged records for Admin review | S | R2 |
| ATT-07 | Mandatory for all roles except Super Admin; monthly report | M | R1 |

### 4.4 Leave and holidays (LV)

| ID | Requirement | P | Rel |
| --- | --- | --- | --- |
| LV-01 | Apply leave: from, to, reason (no types or balances) | M | R2 |
| LV-02 | Manager, Admin or Super Admin approves / rejects; first action wins; employee notified | M | R2 |
| LV-03 | Holiday list maintained by Super Admin; leave and holidays excluded from absence and TAT | M | R1 |

### 4.5 Visitors (VIS)

| ID | Requirement | P | Rel |
| --- | --- | --- | --- |
| VIS-01 | Visitor entry: name, mobile, address, purpose, met with, amount discussed, remarks, photo, signature | M | R2 |
| VIS-02 | Follow-up date and owner creates to-do; outcome recorded | M | R2 |
| VIS-03 | Convert visitor to investor (prefill) | M | R2 |
| VIS-04 | Repeat visit history by mobile | S | R2 |

### 4.6 Wallet and expense books (WAL)

| ID | Requirement | P | Rel |
| --- | --- | --- | --- |
| WAL-01 | Expense books (office, per employee, per purpose); entries Cash In / Cash Out with amount, date, category, mode, party, remark, bill photo; running balance | M | R2 |
| WAL-02 | Wallet per employee; limits per payment, per day, per month | M | R2 |
| WAL-03 | Money request by employee; Super Admin approves and records top-up (amount, mode, reference) | M | R2 |
| WAL-04 | Expense entry on mobile: amount, category, payee, UPI ref, bill photo (mandatory), GPS | M | R2 |
| WAL-05 | Approval above limit: approve, partial approve, flag, reject; one or two levels | M | R2 |
| WAL-06 | Pause / unpause wallet | M | R2 |
| WAL-07 | Approved expenses post to bill book | M | R3 |
| WAL-08 | Import books from current expense app Excel export (entries, categories, parties, opening balances) | M | R2 |
| WAL-09 | Live Scan & Pay via payout API (RazorpayX / Cashfree) from firm account | S | Later |

### 4.7 Accounts and Tally (ACC)

| ID | Requirement | P | Rel |
| --- | --- | --- | --- |
| ACC-01 | Upload bank statement (PDF / Excel) per bank account; AI extracts lines (date, narration, ref, debit, credit, balance) | M | R3 |
| ACC-02 | Preview and correct before save; skip duplicates; keep original file | M | R3 |
| ACC-03 | Bill book: bank lines, cash entries, invoices, purchase bills, wallet expenses | M | R3 |
| ACC-04 | Search: date range, credit / debit / both, type, bank, amount range, text | M | R3 |
| ACC-05 | Auto-match debit to issued cheque or due payout; mark payout Paid on confirm | S | R3 |
| ACC-06 | Ledger mapping and Tally XML export (vouchers); Excel / PDF export | M | R3 |

### 4.8 GST invoices and quotations (GST)

| ID | Requirement | P | Rel |
| --- | --- | --- | --- |
| GST-01 | Masters: firm GSTIN, state, bank, UPI, logo, stamp, signature, terms; items/services with HSN/SAC, unit, rate, GST %; parties with GSTIN and state | M | R3 |
| GST-02 | Quotation: number QT/YYYY-YY/NNN, lines, discount, totals, validity, status, revisions | M | R3 |
| GST-03 | Convert accepted quotation to invoice (editable copy, linked both ways) | M | R3 |
| GST-04 | Tax invoice: gap-free number INV/YYYY-YY/NNN per financial year; CGST+SGST if place of supply = 27 (Maharashtra), else IGST; amount in words; UPI QR | M | R3 |
| GST-05 | Issued invoice cannot be edited or deleted; credit note CN/YYYY-YY/NNN | M | R3 |
| GST-06 | Payment status and outstanding list; posts to bill book and Tally export; monthly GST summary | M | R3 |

### 4.9 Alerts and notifications (NTF)

| ID | Requirement | P | Rel |
| --- | --- | --- | --- |
| NTF-01 | Channels: in-app bell, Android push, desktop browser pop-up, email; tap opens the item | M | R1 |
| NTF-02 | Events and recipients as in the Scope document (payout, maturity, notice, birthday, anniversary, task, TAT, approval, follow-up, leave, wallet, late login summary, cheque book low, invoice overdue, daily summary) | M | R1–R3 |
| NTF-03 | Super Admin sets lead time, morning time, email events; users set sound and channels; critical alerts cannot be turned off | M | R1 |
| NTF-04 | No messages to investors | M | R1 |

### 4.10 AI (AI)

| ID | Requirement | P | Rel |
| --- | --- | --- | --- |
| AI-01 | Bank statement extraction with Claude; result is a draft for human review | M | R3 |
| AI-02 | Mask Aadhaar, PAN, full account numbers before sending | M | R3 |
| AI-03 | Daily request cap and monthly spend cap; every call logged with tokens and cost | M | R3 |
| AI-04 | Add-on: bill photo reading, ledger suggestion, Q&A (read-only), anomaly warnings | S | Later |

## 5. Non-functional requirements

| ID | Area | Requirement |
| --- | --- | --- |
| NFR-01 | Performance | List and detail screens under 1.5 s; PDF note generated under 5 s; 10 concurrent users on a 2 vCPU / 4 GB server |
| NFR-02 | Availability | 24/7; planned maintenance at night; 99.5% monthly uptime target |
| NFR-03 | Security | HTTPS only; JWT access tokens (15 min) + refresh tokens; BCrypt passwords; OTP for new devices; rate-limit login (5 tries / 15 min) |
| NFR-04 | Privacy | Aadhaar, PAN, bank account numbers encrypted at rest (AES-256-GCM); masked in UI, PDFs, logs and AI calls; consent stored (DPDP Act 2023) |
| NFR-05 | Audit | Append-only activity log; money values never hard-deleted (soft delete or reversal entries) |
| NFR-06 | Backup | Daily database dump and file sync to S3; 30-day retention; restore tested monthly |
| NFR-07 | Language | Screens in English; notes and templates in Marathi (Unicode Devanagari) with correct conjuncts in PDF |
| NFR-08 | Devices | Web: latest Chrome / Edge on desktop, 1366 px and up; Android 10+ phones |
| NFR-09 | Time and money | All times stored UTC, shown IST; money stored as integer paise (BIGINT); dates as DATE |
| NFR-10 | Maintainability | Modular monolith; 70% service-layer test coverage on calculation, numbering, TAT and wallet code |
| NFR-11 | Cost | Running cost under ₹4,500/month (server + AI) |

## 6. Acceptance criteria (samples per release)

- **Investment note:** ₹10,00,000 at 2% per month, monthly, payout day 6, opened 27/08/2025 → schedule shows ₹20,000 on the 6th of each month; PDF matches sample layout; Marathi words read "दहा लाख रुपये मात्र" and "वीस हजार".
- **Fixed term:** ₹5,00,000 for 42 months with maturity amount ₹10,00,000 → one maturity row on the maturity date; cheque dated that day.
- **Ref. No.:** two users saving at the same second get different numbers; numbers never skip or repeat.
- **Cheque lock:** issuing the same leaf from two screens at once → second save fails with a clear message.
- **Payout reminder:** payout due 6 Jan → push, desktop and in-app alert to creator and Admin on 4 Jan at the set morning time.
- **Attendance:** login 200 m outside a 100 m radius → rejected; login at 7:12 with 7:00 start and 10-min grace → Late with reason required.
- **TAT:** 4-hour TAT assigned at 5:30 pm with office ending 7:00 pm → due at 10:30 am next working day.
- **Audit:** editing a return amount creates a log entry with old and new values; no API can delete log rows.

## 7. Assumptions and open questions

**Assumptions**

- Single firm, one office, about 10 users; hosted on AWS Lightsail (Mumbai).
- Simple interest; payout day of month shifts to the last day for short months (e.g. 31st → 30 Apr).
- Investment note is the receipt; no SMS or WhatsApp to investors.
- Mobile app is Android only, built in React Native.

**Open questions (owner: client)**

- [ ] Logo and stamp images, signature, last paper Ref. No. (by 8 Dec)
- [ ] Attendance radius and grace minutes; weekly off day(s)
- [ ] Which actions need approval in R2 (APR-02 list to confirm)
- [ ] Is GST registration in place (GSTIN), and what is invoiced?
- [ ] TDS on payouts – needed?
- [ ] Current expense app: books used, live UPI wallets or not; Excel export of each book
- [ ] Sample bank statements from each bank (by 10 Jan)
