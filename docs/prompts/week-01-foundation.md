# Week 1 prompt (4–10 Dec) – Foundation

Paste this into Claude Code from the repository root. Use plan mode first (Shift+Tab), review the
plan, then let it build.

---

Read CLAUDE.md, docs/PRD.md and docs/TRD.md fully before starting.

Build the Week 1 foundation from TRD section 9 (build plan, week 1). Work in this order and
stop after each step so I can review:

1. **Repository scaffolding**
   - Root: `.gitignore`, `.editorconfig`, `README.md` (how to run everything), pnpm workspace
     (`web`, `mobile`, `packages/api-client`).
   - `infra/docker-compose.dev.yml`: PostgreSQL 16, Gotenberg, MailHog. `infra/.env.example`.
   - GitHub Actions `ci.yml`: backend `./mvnw verify`, web lint + test + build, mobile type-check.

2. **Backend skeleton** (`backend/`, Java 21, Spring Boot 3, Maven wrapper)
   - Base package `in.bhairavi.app`, Spring Modulith with a verification test.
   - `shared`: problem+json error handling with error codes, `Money` helpers (paise),
     UUID v7 generator, `Clock` bean (Asia/Kolkata for business dates, UTC storage).
   - Flyway `V001__base.sql`: `app_user`, `user_permission`, `refresh_token`, `trusted_device`,
     `otp_challenge`, `audit_log` (append-only trigger), `firm_settings`, `holiday`,
     `stored_file`, `number_sequence` – columns as in TRD section 4.
   - `audit` module: entity listener + service writing before/after JSON.
   - `files` module: S3 upload and presigned URL (use LocalStack or a local folder adapter in dev).
   - Actuator health, springdoc OpenAPI at `/api/docs`.

3. **Identity (AUTH-01 … AUTH-05)**
   - Login (mobile or email + password, BCrypt), JWT access token (15 min), rotating refresh
     token (hashed, stored), logout, `GET /api/v1/me` returning profile, role, permissions and menu.
   - OTP by email (MailHog in dev) for new devices; trusted devices.
   - Permission codes `MODULE:ACTION`; role defaults; per-user overrides; bulk apply.
   - `@PreAuthorize` on all endpoints; login rate limit (Bucket4j).
   - Seed: Super Admin user from env vars on first start.
   - Tests: login success/failure, refresh rotation, OTP flow, 403 without permission,
     audit row written on user update.

4. **Settings**: firm settings (name, address, registration no., logo/stamp/signature file ids,
   office location, radius, timings, grace, weekly off, alert lead days, morning time), holidays.

5. **Web shell** (`web/`): Vite + React + TS + MUI; login + OTP pages; app layout with sidebar
   menu built from `/me` permissions; route guard; users list, create user, edit permissions
   (checkbox grid, all ticked by default for the role, bulk apply); settings pages.
   Generated API client in `packages/api-client` from the OpenAPI spec.

6. **Mobile skeleton** (`mobile/`): Expo + TypeScript + Expo Router; login + OTP; refresh token
   in secure store; empty Home screen showing the user's name.

Definition of done for the week: `docker compose` dev services start, backend `./mvnw verify`
passes, I can log in on web and mobile as the seeded Super Admin, create an employee with limited
menu rights, log in as that employee and see only those menus, and every change appears in the
audit log.
