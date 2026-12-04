# Technical Requirements Document (TRD)

## 1. Architecture overview

Both apps call one Spring Boot API through Caddy on a single AWS Lightsail server; PostgreSQL and the PDF service run beside it in Docker, and files, alerts, email and AI go to managed external services.

```mermaid
flowchart LR
  subgraph Clients
    WEB["Web app (PWA)<br/>React + TypeScript<br/>office desktops"]
    APP["Android app<br/>React Native (Expo)<br/>employees"]
  end
  subgraph LS["AWS Lightsail (Mumbai) - Docker Compose"]
    CADDY["Caddy<br/>HTTPS, web files"]
    API["Spring Boot API (modular monolith)<br/>identity, audit, settings, investor, investment,<br/>payout, cheque, approval, employee, attendance,<br/>task, leave, visitor, wallet, accounts, billing,<br/>notification, ai, reports + scheduler"]
    PG[("PostgreSQL 16")]
    GB["Gotenberg<br/>HTML to PDF"]
  end
  WEB --> CADDY
  APP --> CADDY
  CADDY --> API
  API --> PG
  API --> GB
  API --> S3["AWS S3<br/>files, backups"]
  API --> FCM["FCM push"]
  API --> WP["Web Push"]
  API --> SMTP["SMTP email"]
  API --> CL["Claude API"]
  API -.later.-> RZP["RazorpayX"]
  FCM -.-> APP
```

The API is the only component that talks to the database and external services; the Android app also receives push alerts from FCM, and live UPI payments through RazorpayX come after R3.

## 2. Tech stack and repository

One repository, three apps (API, web, mobile) sharing generated API types; one Spring Boot modular monolith on one AWS Lightsail server.

| Layer | Choice | Why |
| --- | --- | --- |
| Language / runtime | Java 21 (Temurin), Spring Boot 4.x (latest stable), Maven | Decided; LTS; virtual threads available; Boot 4 per D11 / ADR-001 |
| Module boundaries | Spring Modulith (package-per-module, verified in tests) | Clean modules without microservice overhead |
| Persistence | PostgreSQL 16, Spring Data JPA (Hibernate), Flyway migrations | Decided DB; versioned schema |
| Security | Spring Security, JWT (access + rotating refresh), BCrypt | Stateless API for web and mobile |
| API docs | springdoc-openapi (OpenAPI 3) | Generates TS client for web and mobile |
| Mapping / validation | MapStruct, Jakarta Validation | Less boilerplate, consistent errors |
| Scheduling | Spring @Scheduled + ShedLock (DB lock) | Reminders, TAT, notifications; safe if a 2nd instance is ever added |
| Excel | Apache POI | Cheque export, imports, statements |
| PDF | Thymeleaf HTML templates → Gotenberg (headless Chromium, Docker) | Correct Marathi conjuncts; same HTML for preview and print |
| PDF text | Apache PDFBox | Text layer from bank statement PDFs |
| Files | AWS S3 (Mumbai), private bucket, presigned URLs | Durable, cheap, off-server |
| Push | Firebase Admin SDK (Android FCM); Web Push with VAPID (nl.martijndwars web-push) | Free pop-ups on phone and desktop |
| Email | Spring Mail (SMTP of firm's mailbox) | Free |
| AI | Anthropic Java SDK – Claude Haiku 5.5 default, Sonnet 5.5 for statements | Low cost, structured output |
| Web | React + TypeScript + Vite, MUI, TanStack Query, React Router, React Hook Form + Zod, vite-plugin-pwa | Decided stack; installable desktop app with push |
| Mobile | React Native + TypeScript with Expo (dev build), Expo Router, expo-location, expo-notifications, expo-image-picker, expo-secure-store | Decided RN; Expo speeds builds and push |
| Tests | JUnit 5, AssertJ, Testcontainers, ArchUnit/Modulith; Vitest + Testing Library; Playwright smoke |  |
| CI/CD | GitHub Actions → GHCR images → SSH deploy; EAS Build for Android |  |

**Repository layout**

```
bhairavi/
  backend/                 Spring Boot (Maven)
    src/main/java/in/bhairavi/app/
      identity/  audit/  settings/  files/
      investor/  investment/  payout/  cheque/  approval/
      employee/  attendance/  task/  leave/  visitor/
      wallet/  accounts/  billing/  notification/  ai/  reporting/
      shared/              money, numbering, calendar, errors, security utils
    src/main/resources/
      db/migration/        Flyway V001__*.sql …
      templates/pdf/       investment-note.html, invoice.html, quotation.html
      fonts/               NotoSansDevanagari, NotoSans
  web/                     React + Vite
    src/app  src/features/<module>  src/components  src/api (generated)
  mobile/                  Expo React Native
    app/ (routes)  src/features  src/api (generated)
  packages/api-client/     OpenAPI → TypeScript types + fetch client (shared)
  infra/                   docker-compose.yml, Caddyfile, backup.sh, .env.example
  docs/                    ADRs, runbooks
```

## 3. Back-end design

A modular monolith: each business area is a Spring Modulith module with its own API, service, domain and repository packages; modules talk through public service interfaces or domain events, never through each other's tables.

**Inside each module**

```
investment/
  api/          InvestmentController, request/response DTOs
  application/  InvestmentService (transactions, use cases)
  domain/       Investment, PayoutSchedule, ReturnCalculator, events
  infra/        InvestmentRepository (JPA), mappers
  InvestmentFacade.java   public interface other modules may call
```

**Conventions**

- REST under `/api/v1`; JSON camelCase; dates ISO-8601; timestamps UTC (`timestamptz`), shown IST.
- Money: `long` paise in Java and `BIGINT` in SQL; `BigDecimal` only inside calculations, rounded HALF\_UP to paise.
- IDs: UUID (v7, time-ordered) as primary keys; human numbers (Ref. No., invoice no.) separate columns.
- Errors: RFC 7807 problem+json with `code` (e.g. `CHEQUE_ALREADY_ISSUED`), message, field errors.
- Paging: `?page=0&size=20&sort=createdAt,desc`; filters as query params.
- Every write goes through an application service with `@Transactional`; entities use `@Version` for optimistic locking.
- Cross-module reactions via events (`InvestmentActivated`, `PayoutDue`, `TaskBreached`, `ExpenseApproved`) using Spring Modulith's event publication registry, so events survive a crash.
- Soft delete only (`deleted_at`) for master data; money records are never deleted – corrections are reversal entries.

**Security**

- Login returns access token (JWT, 15 min) and refresh token (opaque, 30 days web / 90 days mobile, stored hashed, rotated on use, revoked on logout).
- OTP (6 digits, 5 min, email in R1) on login from a new device; trusted devices stored per user.
- Authorization: permission codes `MODULE:ACTION` (e.g. `INVESTMENT:CREATE`, `INVESTMENT:OVERRIDE_RETURN`); role grants the maximum, `user_permission` rows narrow it; checked with `@PreAuthorize` and data-scope filters (own / team / all).
- PII encryption: JPA `AttributeConverter` with AES-256-GCM for Aadhaar, PAN, bank account numbers; key from environment (AWS SSM Parameter Store, SecureString); a separate SHA-256 hash column for duplicate checks on PAN / mobile.
- Audit: an entity listener + AOP writes `audit_log` rows (actor, action, entity, before/after JSON, IP, device) in the same transaction; DB role used by the app has INSERT/SELECT only on `audit_log`.
- Login rate limit 5 attempts / 15 min per user and IP (Bucket4j); CORS limited to the web origin; security headers via Caddy.

## 4. Data model

About 45 tables in one PostgreSQL schema; every table has `id uuid`, `created_at`, `created_by`, `updated_at`, `updated_by`, `version`, and master tables add `deleted_at`. Money columns are `bigint` paise.

| Module | Table | Key columns |
| --- | --- | --- |
| identity | `app_user` | name, mobile, email, password\_hash, role, reports\_to, active, last\_login\_at |
| identity | `user_permission` | user\_id, permission\_code, scope (OWN/TEAM/ALL) |
| identity | `refresh_token`, `trusted_device`, `otp_challenge` | token\_hash, expires\_at, device\_id, revoked\_at |
| settings | `firm_settings` | name, address, phone, registration\_no, gstin, state\_code, logo\_file\_id, stamp\_file\_id, signature\_file\_id, office\_lat, office\_lng, radius\_m, office\_start, office\_end, grace\_min, weekly\_off, alert\_lead\_days, morning\_alert\_time |
| settings | `holiday`, `note_template` | date, name; template\_key, language, body (Thymeleaf) |
| shared | `number_sequence` | seq\_key (MOIN/FTIN/QT/INV/CN/CUST), period (2026 or 2026-27), next\_value |
| audit | `audit_log` | actor\_id, action, entity\_type, entity\_id, before\_json, after\_json, ip, device, at (append-only) |
| files | `stored_file` | s3\_key, file\_name, mime, size, entity\_type, entity\_id, doc\_type, version |
| investor | `investor` | customer\_no, name\_en, name\_mr, mobile, mobile\_hash, email, address, dob, anniversary, aadhaar\_enc, pan\_enc, pan\_hash, bank\_account\_enc, ifsc, upi\_id, nominee\_json, consent\_signature\_file\_id, consent\_at |
| investment | `investment` | ref\_no, investor\_id, invest\_date, amount, mode, type (MONTHLY/FIXED), rate\_bp, rate\_basis, frequency, custom\_every, custom\_unit, payout\_day, payout\_mode, tenure\_type, notice\_days, tenure\_months, maturity\_date, maturity\_amount, override\_reason, status, security\_cheque\_id, created\_by, remarks |
| payout | `payout` | investment\_id, seq\_no, due\_date, amount, kind (RETURN/MATURITY), status (DUE/PAID/OVERDUE/SKIPPED), paid\_on, paid\_mode, paid\_ref |
| cheque | `bank_account`, `cheque_book` | bank, branch, account\_no\_enc, ifsc, active; bank\_account\_id, first\_no, last\_no |
| cheque | `cheque_leaf` | book\_id, cheque\_no, status, purpose, issued\_to, amount, cheque\_date, maturity\_date, investment\_id, remark, colour; unique (book\_id, cheque\_no) |
| cheque | `cheque_event` | leaf\_id, event (ISSUED/RETURNED/STOP…), remark, at |
| approval | `approval_request` | entity\_type, entity\_id, action, payload\_before, payload\_after, maker\_id, checker\_id, status, decision, reason, decided\_at |
| employee | `employee_profile` | user\_id, photo\_file\_id, joining\_date, salary, address, documents |
| attendance | `attendance` | user\_id, work\_date, in\_at, in\_lat, in\_lng, in\_accuracy, in\_mocked, out\_at, out\_lat, out\_lng, status (PRESENT/LATE/OUT\_ON\_DUTY/ABSENT), late\_reason, task\_id, flagged |
| leave | `leave_request` | user\_id, from\_date, to\_date, reason, status, decided\_by |
| task | `task_type` | name, default\_tat\_min, auto\_source |
| task | `task` | title, details, type\_id, assignee\_id, assigner\_id, priority, outside\_office, entity\_type, entity\_id, due\_at, tat\_min, status, sla\_state (GREEN/AMBER/RED), paused\_min, recurrence\_rule, parent\_id, done\_remark |
| visitor | `visitor`, `visitor_followup` | name, mobile, purpose, met\_with, amount\_discussed, signature\_file\_id; visitor\_id, due\_date, owner\_id, outcome |
| wallet | `expense_book`, `book_entry` | name, owner\_id; book\_id, kind (IN/OUT), amount, entry\_date, category\_id, mode, party\_id, remark, bill\_file\_id |
| wallet | `wallet`, `wallet_ledger` | user\_id, status, per\_payment\_limit, daily\_limit, monthly\_limit; wallet\_id, type (TOPUP/EXPENSE/REVERSAL/ADJUST), amount, ref, approval\_id |
| wallet | `money_request`, `expense` | wallet\_id, amount, reason, status; wallet\_id, amount, category\_id, payee, upi\_ref, bill\_file\_id, lat, lng, status, approved\_amount |
| accounts | `party`, `category` | shared parties (name, mobile, gstin, state\_code), categories (code, name, archived) |
| accounts | `bank_statement`, `statement_line` | bank\_account\_id, file\_id, period, status; statement\_id, txn\_date, narration, ref, debit, credit, balance, dedupe\_hash |
| accounts | `bill_book_entry` | source (BANK/CASH/INVOICE/PURCHASE/WALLET), source\_id, entry\_date, dr, cr, ledger\_id, narration, bank\_account\_id |
| accounts | `ledger_map` | key (bank, party, category), tally\_ledger\_name |
| billing | `item` | name, hsn\_sac, unit, rate, gst\_rate\_bp |
| billing | `quotation`, `quotation_line` | number, party\_id, date, valid\_till, status, revision\_of; item\_id, qty, rate, discount, gst\_rate |
| billing | `invoice`, `invoice_line`, `credit_note` | number, quotation\_id, party\_id, place\_of\_supply, taxable, cgst, sgst, igst, total, status, paid\_amount |
| notification | `notification` | user\_id, event, title, body, deep\_link, read\_at, created\_at |
| notification | `notification_outbox` | notification\_id, channel (PUSH/WEB/EMAIL), status, attempts, next\_try\_at, error |
| notification | `device_token`, `web_push_subscription`, `notification_pref` | user\_id, fcm\_token; endpoint, p256dh, auth; event, channel, enabled |
| ai | `ai_call` | purpose, model, input\_tokens, output\_tokens, cost\_micro\_usd, status, entity\_id |

**Key constraints**

- `cheque_leaf`: an issue is an `UPDATE … WHERE id = ? AND status = 'AVAILABLE'` plus version check; 0 rows updated → `CHEQUE_ALREADY_ISSUED`.
- `investment.ref_no`, `invoice.number`, `quotation.number`, `credit_note.number`: unique.
- `statement_line.dedupe_hash`: unique per bank account.
- `audit_log`: no UPDATE/DELETE grant; trigger rejects changes.

## 5. API design

REST over HTTPS, `/api/v1`, OpenAPI spec generated by springdoc and turned into the shared TypeScript client; actions that change state but are not plain updates use verb sub-resources (`/investments/{id}/activate`).

| Module | Endpoints (main) | Rel |
| --- | --- | --- |
| auth | `POST /auth/login`, `POST /auth/otp/verify`, `POST /auth/refresh`, `POST /auth/logout`, `GET /me` (profile + permissions + menu) | R1 |
| users | `GET/POST /users`, `GET/PATCH /users/{id}`, `PUT /users/{id}/permissions`, `POST /users/permissions/bulk`, `POST /users/{id}/deactivate` | R1 |
| settings | `GET/PUT /settings/firm`, `GET/PUT /settings/office`, `GET/POST/DELETE /holidays`, `GET/PUT /note-templates/{key}` | R1 |
| files | `POST /files` (multipart, returns id), `GET /files/{id}/url` (presigned, 5 min) | R1 |
| investors | `GET/POST /investors`, `GET/PATCH /investors/{id}`, `GET /investors/duplicates?mobile=&pan=`, `POST /investors/{id}/consent` | R1 |
| investments | `POST /investments/preview` (calculate, no save), `POST /investments`, `GET /investments?status=&investorId=`, `GET /investments/{id}`, `PATCH /investments/{id}/payout-amount` (Admin), `POST /investments/{id}/activate`, `POST /investments/{id}/notice`, `POST /investments/{id}/cancel`, `POST /investments/{id}/mature`, `GET /investments/{id}/note.pdf` | R1/R2 |
| payouts | \`GET /payouts?due=today | week |
| cheques | `GET/POST /bank-accounts`, `GET/POST /cheque-books`, `GET /cheque-leaves?status=&bookId=`, `POST /cheque-leaves/{id}/issue`, `POST /cheque-leaves/{id}/return`, `POST /cheque-leaves/{id}/status`, `GET /cheque-leaves/export.xlsx` | R1/R2 |
| approvals | \`GET /approvals?mine= | pending=` ,  `POST /approvals/{id}/approve` ,  `POST /approvals/{id}/reject` ,  `POST /approvals/{id}/partial\` |
| audit | `GET /audit-log?from=&to=&userId=&entity=&action=` (Super Admin) | R1 |
| employees | `GET/POST /employees`, `GET/PATCH /employees/{id}` | R1 |
| attendance | `POST /attendance/check-in`, `POST /attendance/check-out`, `GET /attendance/me?month=`, \`GET /attendance?date= | month=&userId=\` |
| tasks | `GET /tasks/today`, `GET /tasks?assignee=&status=&sla=`, `POST /tasks`, `PATCH /tasks/{id}`, `POST /tasks/{id}/status`, `POST /tasks/{id}/accept`, `POST /tasks/{id}/reopen`, `POST /tasks/{id}/hold`, `GET/PUT /task-types` | R1/R2 |
| leave | `POST /leaves`, \`GET /leaves?mine= | pending=` ,  `POST /leaves/{id}/approve` ,  `POST /leaves/{id}/reject\` |
| visitors | `GET/POST /visitors`, `POST /visitors/{id}/followups`, `POST /visitors/{id}/convert` | R2 |
| wallet | `GET/POST /expense-books`, `GET/POST /expense-books/{id}/entries`, `GET /wallets/me`, `GET/POST /wallets`, `PATCH /wallets/{id}/limits`, `POST /wallets/{id}/pause`, `POST /wallets/{id}/topups`, `POST /money-requests`, `POST /expenses`, `POST /imports/expense-app` (Excel) | R2 |
| accounts | `POST /bank-statements` (upload), `GET /bank-statements/{id}/lines` (staging), `POST /bank-statements/{id}/commit`, `GET /bill-book?from=&to=&dc=&type=&q=`, `POST /bill-book/cash`, `GET/PUT /ledger-map`, `GET /exports/tally.xml?from=&to=` | R3 |
| billing | `GET/POST /items`, `GET/POST /parties`, `GET/POST /quotations`, `POST /quotations/{id}/revise`, `POST /quotations/{id}/convert`, `GET/POST /invoices`, `POST /invoices/{id}/issue`, `POST /invoices/{id}/payments`, `POST /invoices/{id}/credit-note`, `GET /invoices/{id}.pdf` | R3 |
| notifications | `GET /notifications`, `POST /notifications/read`, `POST /devices` (FCM token), `POST /web-push/subscribe`, `GET/PUT /notification-prefs` | R1 |
| reports | `GET /reports/dashboard`, `GET /reports/tat?month=`, `GET /reports/attendance?month=`, `GET /reports/gst-summary?month=` | R2/R3 |

**Example: calculation preview**

```
POST /api/v1/investments/preview
{ "amount": 100000000, "type": "MONTHLY", "rateBp": 200, "rateBasis": "PER_MONTH",
  "frequency": "MONTHLY", "payoutDay": 6, "investDate": "2025-08-27",
  "tenureType": "OPEN", "noticeDays": 30 }
→ 200 { "payoutPerPeriod": 2000000, "firstDueDate": "2025-09-06",
         "schedulePreview": [ { "dueDate": "2025-09-06", "amount": 2000000 }, … ],
         "amountInWordsEn": "Ten Lakh Rupees Only", "amountInWordsMr": "दहा लाख रुपये मात्र" }
```

Amounts are in paise (₹10,00,000 = 100000000) and rates in basis points (2% = 200).

## 6. Key component designs

The parts most likely to cause money or trust errors – calculation, numbering, cheque lock, attendance, TAT, alerts – are designed here so they are built once, tested hard and reused.

### 6.1 Return calculation and payout schedule (`investment.domain.ReturnCalculator`)

```latex
\text{payout per period} = \text{principal} \times \frac{\text{rate}_{bp}}{10000} \times \frac{\text{months in period}}{\text{basis months}}
```

- Basis months = 1 (per month) or 12 (per year). Period months: monthly 1, quarterly 3, yearly 12, 2-yearly 24; custom N months = N; custom N days uses N/30 (per month) or N/365 (per year).
- Rounded HALF\_UP to paise once per period amount; never accumulate rounded values.
- Due dates on `payoutDay`; if the month is shorter, use its last day (31 → 30 Apr, 28/29 Feb).
- Open tenure: generate the next 12 months of rows; a nightly job extends the schedule; notice closes it.
- Fixed term: maturity date = invest date + tenure months; maturity amount = principal + principal × rate × months / basis, or the entered amount; one MATURITY row.
- Pure function, unit-tested with the client's two sample notes and edge dates.

### 6.2 Numbering (`shared.numbering`)

- `number_sequence(seq_key, period, next_value)`; `SELECT … FOR UPDATE` inside the saving transaction, increment, format, commit – gap-free and safe under concurrency.
- Formats: `MOIN027/2026`, `FTIN001/2026` (calendar year); `QT/2026-27/001`, `INV/2026-27/001`, `CN/2026-27/001` (financial year Apr–Mar); start values seeded from the paper register.
- Number taken only when an investment is activated (not on draft) and when an invoice is issued.

### 6.3 Cheque issue lock

- Issue = conditional update on `status = 'AVAILABLE'` + `@Version`; failure returns 409 `CHEQUE_ALREADY_ISSUED`.
- The investment save and the cheque issue run in one transaction; if either fails, both roll back.
- Every change writes a `cheque_event` row; Excel export reads leaves grouped by book ("6276-6325" title row, green/red fill via POI cell styles).

### 6.4 Attendance

- App sends lat, lng, accuracy, `mocked` flag (Android), device time; server uses its own clock for the record.
- Server checks distance with the haversine formula against office location; inside if distance ≤ radius + min(accuracy, 50 m).
- Late if server time > office start + grace; reason required (400 `LATE_REASON_REQUIRED` until given).
- Outside allowed only if the user has an outside-office task for today; task id saved.
- Mocked or poor accuracy (> 100 m) → saved but `flagged` for Admin.

### 6.5 TAT engine (`task.domain.WorkCalendar`)

- `addWorkingMinutes(start, minutes)` walks office hours day by day, skipping weekly off and holidays.
- `due_at` computed at assignment; on hold adds paused minutes and recomputes.
- Job every 5 min (ShedLock): GREEN → AMBER at 80% of TAT, → RED at due; publishes `TaskAmber` / `TaskBreached`; escalation to Super Admin 2 working hours after breach.

### 6.6 Alerts pipeline (`notification`)

1. A module publishes an event (e.g. `PayoutDue`).
2. `NotificationService` resolves recipients and preferences, writes one `notification` row per user and one `notification_outbox` row per channel – same transaction.
3. Dispatcher job (every 30 s) sends: FCM via Firebase Admin, Web Push via VAPID, email via SMTP; retries with backoff (1, 5, 15, 60 min); dead tokens removed.
4. Daily reminder job at the configured morning time (default 9:00 IST) creates payout, maturity, notice, birthday, anniversary and follow-up events; idempotent per (event, entity, date).

### 6.7 PDF generation (`files.pdf`)

- Thymeleaf renders HTML from `note_template` (Marathi clauses with placeholders) + data; fonts embedded (Noto Sans Devanagari).
- HTML posted to Gotenberg (Chromium) → PDF; stored in S3 and linked to the investment; regenerated on change.
- `AmountInWords` utility: Indian system (lakh, crore) in English and Marathi; `MarathiDigits` converter for ०–९.

### 6.8 AI integration (`ai`)

- `AiClient` wraps the Anthropic Java SDK; model per purpose: statements → Sonnet 5.5, everything else → Haiku 5.5.
- Structured output via a JSON schema per purpose (statement lines, bill fields); response validated before use.
- Masker removes Aadhaar, PAN and account-number patterns before sending.
- Every call logged in `ai_call`; daily request cap and monthly spend cap in settings; above cap → manual entry fallback.

### 6.9 Bank statement import (`accounts`)

1. Upload → store file → detect type.
2. Excel/CSV: column mapping per bank (saved after first mapping). PDF: PDFBox text; if a known bank layout parser matches use it, else AI extraction.
3. Lines saved to staging with `dedupe_hash` = hash(account, date, amount, ref, balance); duplicates marked.
4. User reviews, edits, commits → `bill_book_entry` rows; balance continuity check warns on gaps.

### 6.10 Tally export

- XML `ENVELOPE / IMPORTDATA / REQUESTDATA / TALLYMESSAGE / VOUCHER` with voucher types Receipt, Payment, Sales, Journal; ledger names from `ledger_map`; unmapped ledgers block export with a list.
- Tested by importing into TallyPrime (free edition) on a sample company.

### 6.11 Wallet (reuses FinDesk wallet logic)

- Balance = sum of `wallet_ledger`; entries immutable; corrections via REVERSAL.
- Limit checks before saving an expense; above limit → approval request; partial approval writes approved\_amount and a reversal for the difference.
- Pause blocks new expenses and money requests.
- `PayoutProvider` interface left in place for live Scan & Pay later (RazorpayX / Cashfree, idempotency key, signed webhook).

### 6.12 Approvals engine (`approval`)

- `ApprovableAction` interface per action type: `validate()`, `apply(payloadAfter)`, `onReject()`.
- Request stores before/after JSON; entity shows `PENDING_APPROVAL`; maker ≠ checker enforced; checker role rules from settings.
- Feature flag per action so approvals can be switched on in R2 without code changes in R1 flows.

## 7. Web app and mobile app

Both clients use the same generated API client and the same permission model from `GET /me`; the web app covers every module, the Android app covers only what employees do away from a desk.

**Web (React + TypeScript + Vite)**

- Structure: `src/app` (providers, router, auth guard), `src/features/<module>` (pages, components, hooks), `src/components` (shared UI), `src/api` (generated client + TanStack Query hooks). Same pattern as FinDesk, so its wallet screens drop in.
- Menu and routes built from `/me` permissions; buttons hidden when an action is not allowed; the API still enforces it.
- Forms: React Hook Form + Zod schemas mirroring server validation; money inputs in rupees, sent as paise.
- Tables: MUI DataGrid with server paging, filters in the URL.
- Investment form shows a live calculation preview (`/investments/preview`) before save.
- PWA: installable desktop app; service worker receives Web Push and shows desktop pop-ups; clicking opens the deep link.
- Token storage: access token in memory, refresh token in an httpOnly secure cookie.

**Mobile (React Native + Expo, Android)**

| Release | Screens |
| --- | --- |
| R1 | Login + OTP; Home (my details, salary, today's work); Attendance (check-in / check-out, late reason, outside-office); To-do list and detail (status, remark, photo); Notifications |
| R2 | Leave apply and status; Wallet (balance, add expense with camera bill photo, money request, history); Visitor quick entry with signature pad |
| Later | Live Scan & Pay (QR scan); offline queue and sync |

- Expo dev build (not Expo Go) for FCM push and background location permission prompts; `expo-notifications` with FCM, `expo-location` (foreground only, high accuracy, `mocked` flag), `expo-image-picker` for bills, `expo-secure-store` for refresh token.
- Navigation with Expo Router; data with TanStack Query; same Zod schemas as web via `packages/api-client`.
- First-run checklist screen: allow notifications, allow location, remove battery restriction (Xiaomi / Vivo / Oppo / Realme).
- Release: EAS Build → AAB → Google Play internal testing track (staff installs from Play); version check on login forces update when the API needs it.

## 8. Infrastructure, deployment and testing

One AWS Lightsail server in Mumbai runs everything in Docker; files and backups live in S3, so the server can be rebuilt from scratch in under an hour.

**Production (about ₹2,600/month)**

| Component | Setup |
| --- | --- |
| Server | Lightsail Linux 4 GB / 2 vCPU / 80 GB, Ubuntu 24.04, static IP, firewall: 80, 443 open; 22 only from your IP |
| Containers (Docker Compose) | `caddy` (HTTPS with automatic certificates, serves web build, reverse proxy `/api`), `api` (Spring Boot, Temurin 21 JRE, -Xmx1g), `postgres` (16, data on volume), `gotenberg` (PDF) |
| Files | S3 bucket `bhairavi-files` (private, versioning on, Mumbai); IAM user with access to this bucket only |
| Backups | Nightly `pg_dump` → S3 `backups/` with 30-day lifecycle; Lightsail automatic daily snapshot (7 days); monthly restore test on local Docker |
| Secrets | `.env` on server (chmod 600) loaded from AWS SSM Parameter Store at deploy: DB password, JWT keys, encryption key, Firebase service account, VAPID keys, SMTP, Anthropic key, S3 keys |
| Domain | `app.<firm-domain>` (web) and `/api` on the same host |
| Monitoring | Spring Actuator `/health`; free uptime monitor (every 5 min, email alert); JSON logs with rotation; error emails from a Logback SMTP appender |
| Hardening | SSH keys only, fail2ban, unattended security upgrades, Postgres not exposed outside Docker |

**Environments**

- Local: `docker compose -f infra/docker-compose.dev.yml up` (Postgres, Gotenberg, MailHog); API and web run from the IDE.
- Production: Lightsail. A staging copy can run on the same server under a separate compose project for UAT weeks, then be stopped to save memory.

**CI/CD (GitHub Actions)**

1. On pull request: backend `mvn verify` (unit + Testcontainers + Modulith checks), web lint + Vitest + build, mobile type-check.
2. On merge to `main`: build API image → push to GHCR; build web → bundle into Caddy image.
3. Deploy job (manual approval): SSH → `docker compose pull && docker compose up -d`; Flyway migrates on start; health check; automatic rollback to previous tag if unhealthy.
4. Mobile: `eas build --platform android` → upload to Play internal track.

**Testing strategy**

| Level | What | Tools |
| --- | --- | --- |
| Unit | ReturnCalculator, numbering, AmountInWords (EN/MR), WorkCalendar, wallet limits, GST split | JUnit 5, AssertJ |
| Integration | Repositories, cheque lock under concurrency, approval flow, notification outbox | Testcontainers (Postgres) |
| Architecture | Module boundaries, no cycles | Spring Modulith, ArchUnit |
| API | Contract matches OpenAPI; auth and permission checks per endpoint | MockMvc / REST Assured |
| Web | Forms, guards, key pages | Vitest, Testing Library |
| End-to-end smoke | Create investor → investment → note PDF → payout reminder; check-in; assign to-do | Playwright |
| UAT | Client tests each release against PRD IDs and acceptance criteria | Checklist in this doc |

## 9. Build plan, decisions and risks

The build follows the three releases; each week ends with something runnable on the dev environment, and money logic is test-first.

**Build plan**

| Week | Dates | Back end | Web | Mobile |
| --- | --- | --- | --- | --- |
| 1 | 4–10 Dec | Repo, CI, Docker dev, Flyway base; identity (login, JWT, OTP, users, permissions); audit; settings; files on S3 | Shell: login, layout, menu from permissions, users and rights screens | Expo project, login, token storage |
| 2 | 11–17 Dec | Investors; ReturnCalculator + preview; numbering; investments; cheque module + Excel export | Investor and investment forms with live preview; cheque register | – |
| 3 | 18–24 Dec | Note PDF (Gotenberg, templates, words EN/MR); payouts + daily reminder job; notification pipeline (in-app, FCM, Web Push, email); tasks + TAT engine; employees + salary | Note preview/print; payout list; to-do board; notification bell; PWA push | Push registration; today's work |
| 4 | 25–29 Dec | Attendance API; reports (attendance, payouts); hardening; full test pass | Attendance views; settings screens | Attendance check-in/out; to-do status; notifications |
| – | 30–31 Dec | Deploy to Lightsail; load existing investors, cheques; training |  | Play internal track |
| R1 live | 1 Jan |  |  |  |
| 5–7 | 2–20 Jan | Approvals engine; cheque return, notice, cancel, mature; leave; visitors + signature; wallet and books (from FinDesk) + import; dashboard; recurring tasks; mock-location flags | Approvals inbox; leave; visitors; wallet and books; dashboard | Leave; wallet, expense with camera, money request |
| R2 live | 20 Jan |  |  |  |
| 8–11 | 21 Jan–15 Feb | Statements + AI; bill book; ledger map; Tally XML; GST masters, quotations, invoices, credit notes; GST summary | Accounts, bill book, Tally export; billing screens and PDFs; reports | Fixes |
| R3 live | 15 Feb |  |  |  |

**Decision log**

| # | Decision | Reason |
| --- | --- | --- |
| D1 | AWS Lightsail Mumbai, Docker Compose | 24/7, low cost, simple to run alone |
| D2 | React Native (Expo) for Android | Client choice; Expo speeds push and builds |
| D3 | Single firm | Client choice; firm details still kept in `firm_settings`, not hard-coded |
| D4 | Java 21, Spring Boot 3, Maven | Client choice; LTS |
| D5 | Modular monolith (Spring Modulith) | One developer, one server; clear modules |
| D6 | Money in paise, rates in basis points | No floating-point errors |
| D7 | HTML → PDF with Gotenberg (Chromium) | Correct Marathi rendering |
| D8 | Files in S3, DB on server with nightly dumps to S3 | Server rebuildable; cheap |
| D9 | Claude Haiku 5.5 default, Sonnet 5.5 for statements | Cost under ₹300/month |
| D10 | Approvals behind feature flags | R1 flows ship without approvals, switched on in R2 |
| D11 | Spring Boot 4.x + Spring Modulith 2.x instead of 3.x (ADR-001, 4 Dec 2026) | Spring Boot 3.x open-source support ended 30 Jun 2026 |
| D12 | API client: openapi-typescript + openapi-fetch (ADR-002, 4 Dec 2026) | Types-only generation, same client on web and mobile, no Java codegen |

**Risks**

| Risk | Effect | Mitigation |
| --- | --- | --- |
| Client inputs late (logo, stamp, templates, statements) | Dates slip | Inputs list with dates; placeholders used until received |
| Separate mobile codebase (RN) | Extra effort in Dec | Mobile limited to attendance, to-dos and alerts in R1 |
| Bank PDF formats vary | Statement import errors | Excel first; AI fallback; review screen before commit |
| Single developer | Knowledge and continuity risk | ADRs in `docs/`, runbooks, automated backups, infra as code |
| Marathi rendering | Wrong conjuncts in notes | Chromium rendering + font embedded; sign-off on sample note in week 3 |

**Technical questions to confirm before week 2**

- [ ] First payout date: invested 27 Aug with payout day 6 → first payout 6 Sep (full amount), 6 Oct (after a full month), or pro-rata on 6 Sep?
- [ ] Domain name for the app (e.g. app.bhairaviinvestors.in) and who owns the DNS.
- [ ] GitHub account / organisation for the private repository.
- [ ] Firm email account (SMTP) to send OTP and alert emails.
