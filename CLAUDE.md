# Bhairavi Investor's Management App

Single-firm business app for Bhairavi Investor's (Lohoner, Nashik): investors and investments,
investment notes (English + Marathi), payouts, cheque register, staff attendance, to-dos with TAT,
leave, visitors, employee wallet, accounts (bank statements, bill book, Tally), GST invoices.
About 10 staff users. Investors never log in.

**Read before working:** `docs/PRD.md` (what to build, requirement IDs) and `docs/TRD.md`
(how to build it: architecture, data model, API, component designs, build plan).
The PRD/TRD are the source of truth. If code and docs disagree, stop and ask.

## Releases (dates are fixed)
- R1 – 1 Jan 2027: auth, roles, menu rights, audit, employees, investors, investments, return
  calculation, Ref. No., investment note PDF, payouts + reminders, cheque register + export,
  to-do with TAT, alerts (in-app, FCM, web push, email). Android: login, attendance, today's work.
- R2 – 20 Jan 2027: approvals, cheque return, notice, leave, visitors, signature, wallet + expense
  books + import, dashboard. Android: leave, wallet.
- R3 – 15 Feb 2027: bank statements + AI, bill book, Tally export, GST invoices/quotations.
Anything not in the current release goes to a later one. Do not build ahead.

## Tech stack
- Backend: Java 21, Spring Boot 4 (ADR-001), Maven, Spring Modulith 2, Spring Data JPA, Flyway, PostgreSQL 16,
  Spring Security (JWT access 15 min + rotating refresh), MapStruct, springdoc-openapi, ShedLock,
  Apache POI, PDFBox, Thymeleaf + Gotenberg (PDF), Firebase Admin (FCM), web-push (VAPID),
  Spring Mail, AWS SDK v2 (S3), Anthropic Java SDK.
- Web: React + TypeScript + Vite, MUI, TanStack Query, React Router, React Hook Form + Zod, PWA.
- Mobile: React Native + TypeScript with Expo (dev build), Expo Router, expo-location,
  expo-notifications, expo-image-picker, expo-secure-store. Android only.
- Infra: AWS Lightsail (Mumbai), Docker Compose (caddy, api, postgres, gotenberg), S3, GitHub Actions.

## Repository layout
```
backend/   Spring Boot. Base package in.bhairavi.app, one package per module:
           identity audit settings files investor investment payout cheque approval employee
           attendance task leave visitor wallet accounts billing notification ai reporting shared
           Inside a module: api/ application/ domain/ infra/ + <Module>Facade (public API)
web/       React app: src/app, src/features/<module>, src/components, src/api (generated)
mobile/    Expo app: app/ (routes), src/features, src/api (generated)
packages/api-client/   TypeScript client generated from the backend OpenAPI spec
infra/     docker-compose*.yml, Caddyfile, backup.sh, .env.example
docs/      PRD.md, TRD.md, adr/, prompts/
```

## Commands (create these in week 1 and keep them working)
- Dev services: `docker compose -f infra/docker-compose.dev.yml up -d` (postgres, gotenberg, mailhog)
- Backend: `cd backend && ./mvnw spring-boot:run` · tests: `./mvnw verify`
- Web: `cd web && pnpm dev` · tests: `pnpm test` · lint: `pnpm lint`
- Mobile: `cd mobile && npx expo start` (dev build) · types: `pnpm tsc --noEmit`
- API client: `pnpm --filter api-client generate` (backend must be running)

## Rules that must never be broken
- **Money** is `long` paise in Java and `BIGINT` in SQL. Rates are basis points (2% = 200).
  Use `BigDecimal` only inside calculations, round HALF_UP to paise once. Never use double/float.
- **Dates/times**: timestamps `timestamptz` in UTC, shown in IST (Asia/Kolkata). Business dates `DATE`.
- **IDs**: UUID v7 primary keys. Human numbers (Ref. No., invoice no.) are separate unique columns.
- **Numbers** (MOIN###/YYYY, FTIN###/YYYY, QT/INV/CN per financial year) come only from
  `shared.numbering` using `number_sequence` with `SELECT ... FOR UPDATE`. Never compute max()+1.
- **Cheque issue** is a conditional update `WHERE status = 'AVAILABLE'` + `@Version`; 0 rows → 409
  `CHEQUE_ALREADY_ISSUED`.
- **Modules** talk only through `*Facade` interfaces or domain events. Never inject another
  module's repository. Spring Modulith verification test must pass.
- **Migrations**: Flyway only (`backend/src/main/resources/db/migration/V###__desc.sql`).
  Never edit a migration that has been committed; add a new one.
- **Money records are never deleted** – corrections are reversal entries. Master data uses `deleted_at`.
- **Audit**: every create/update/delete/approve/export writes `audit_log` (before/after JSON).
  `audit_log` is append-only.
- **PII**: Aadhaar, PAN, bank account numbers are encrypted with the AES-GCM `AttributeConverter`,
  masked in API responses unless the caller has `PII:VIEW`, never logged, masked before any AI call.
- **Security**: every endpoint has `@PreAuthorize` with a permission code `MODULE:ACTION` and a test
  that a user without it gets 403. Data scope (OWN/TEAM/ALL) applied in queries.
- **Errors**: RFC 7807 problem+json with a stable `code` (e.g. `LATE_REASON_REQUIRED`).
- **Secrets** never in code or git. Use `.env` (git-ignored) and keep `infra/.env.example` updated.
- **No messages to investors** (no SMS/WhatsApp/email to investors). Alerts go to staff only.

## Testing rules
- Test-first for: ReturnCalculator, numbering, AmountInWords (English + Marathi, Indian lakh/crore),
  MarathiDigits, WorkCalendar (TAT), attendance geo/late rules, wallet limits, GST CGST/SGST/IGST split.
- Use the client's sample notes as fixtures: ₹10,00,000 at 2%/month, payout day 6 → ₹20,000/month;
  ₹5,00,000 fixed 42 months → ₹10,00,000 on 06/04/2029.
- Integration tests with Testcontainers PostgreSQL (no H2).
- Every PRD acceptance criterion in `docs/PRD.md` section 6 must have an automated test.

## How to work in this repo
- Work on one PRD requirement ID (or a small group) at a time. Start with a short plan, then code.
- Put requirement IDs in commit messages: `feat(investment): INVT-02 calculation preview`.
- After finishing a task: run backend `./mvnw verify` and web/mobile type-check; fix failures before
  saying it is done.
- When you make an architecture decision not in the TRD, add an ADR in `docs/adr/` and a row in the
  TRD decision log.
- Do not guess business rules. Open questions are listed at the end of `docs/PRD.md` and `docs/TRD.md`
  (for example: first payout date rule). Ask the developer.

## Glossary
- Investment note: the A4 document given to the investor; also the receipt. Header in English,
  clauses in Marathi (editable templates in `note_template`).
- MOIN / FTIN: Ref. No. prefixes for monthly-return and fixed-term investments.
- Security cheque: one firm cheque per investment (principal, date BLANK, or maturity amount dated
  on maturity). Payouts go by PhonePe/UPI/NEFT, not by cheque.
- TAT: turnaround time for a to-do, counted in office working minutes.
- Super Admin = owner. Roles: SUPER_ADMIN, ADMIN, MANAGER, EMPLOYEE.
