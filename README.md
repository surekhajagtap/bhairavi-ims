# Bhairavi Investor's Management App

Business app for Bhairavi Investor's: investors and investments, investment notes, payouts, cheque register,
staff attendance, to-dos with TAT, alerts, and later approvals, wallet, accounts and GST invoices.

- What to build: [docs/PRD.md](docs/PRD.md)
- How to build it: [docs/TRD.md](docs/TRD.md)
- Rules for working in this repo: [CLAUDE.md](CLAUDE.md)
- Progress per requirement: [docs/checklist.md](docs/checklist.md)
- Architecture decisions: [docs/adr/](docs/adr/)

## Repository layout

| Folder | What |
| --- | --- |
| `backend/` | Spring Boot 4 API (Java 21, Maven), package `in.bhairavi.app` |
| `web/` | React + TypeScript + Vite office app (PWA) |
| `mobile/` | Expo React Native Android app for employees |
| `packages/api-client/` | TypeScript client generated from the API's OpenAPI spec |
| `infra/` | Docker Compose files, Postgres init, Caddy, backups, `.env.example` |
| `docs/` | PRD, TRD, ADRs, checklist, Claude Code prompts |

## Prerequisites

- Docker with Docker Compose v2
- Java 21 (Temurin). Maven is not needed; the backend uses the Maven wrapper `./mvnw`.
- Node.js 22.12 or newer and pnpm 10 (`corepack enable` installs the pnpm version pinned in `package.json`)
- For mobile: an Android phone or emulator and an Expo dev build

## First-time setup

```bash
cp infra/.env.example infra/.env      # then fill in values; never commit infra/.env
pnpm install
```

## Run locally

```bash
# Dev services: PostgreSQL 16 (5432), Gotenberg (3000), MailHog (SMTP 1025, UI http://localhost:8025)
docker compose -f infra/docker-compose.dev.yml up -d

# Backend (available from week 1 step 2)
cd backend && ./mvnw spring-boot:run      # API docs at http://localhost:8080/api/docs
cd backend && ./mvnw verify               # all backend tests (needs Docker for Testcontainers)

# Web (from step 5)
cd web && pnpm dev                         # http://localhost:5173
pnpm --filter web test && pnpm --filter web lint

# Mobile (from step 6)
cd mobile && npx expo start
pnpm --filter mobile typecheck

# Regenerate the TypeScript API client (backend must be running)
pnpm --filter api-client generate
```

Stop dev services with `docker compose -f infra/docker-compose.dev.yml down`. Add `-v` to also wipe the database.

### Database roles

Postgres has two roles, created on the first start of an empty volume by `infra/postgres/init/01-app-role.sh`:

- `bhairavi_owner` owns the schema and runs Flyway migrations.
- `bhairavi_app` is what the API uses at runtime. It cannot update or delete `audit_log` rows (AUD-02).

If you change these names or passwords after the volume exists, recreate it with `down -v`.

## CI

`.github/workflows/ci.yml` runs on every pull request and push to `main`: backend `./mvnw verify`,
web lint + test + build, and mobile type-check. Each job starts running once its folder exists.
