# ADR-002: TypeScript API client from openapi-typescript + openapi-fetch

- Status: Accepted (Week 1 step 5, 4 Dec 2026)
- Context: TRD section 7 says web and mobile share one client "generated from the backend OpenAPI spec"
  (risk R-13: client drift). It does not name a generator.

## Decision

`packages/api-client` uses **openapi-typescript** (types only, from `openapi.json`) and **openapi-fetch**
(a ~6 kB typed `fetch` wrapper). `pnpm --filter api-client generate` downloads the spec from the running
backend and regenerates `src/schema.d.ts`; `generate:offline` regenerates from the committed `openapi.json`.
TanStack Query hooks are written by hand per feature in `web/src/features/<module>/api.ts`.

## Why

- No Java runtime or template engine needed (unlike openapi-generator); output is plain types, easy to review in diffs.
- Same client works in React Native (plain `fetch`), so mobile reuses it unchanged.
- Paths, params, bodies and responses are all type-checked; a renamed backend field breaks `tsc` in web and mobile.
- Alternatives considered: openapi-generator `typescript-fetch` (heavy, class-based output), orval (generates
  hooks too, but couples the client to TanStack Query and is harder to use from mobile).

## Consequences

- The committed `openapi.json` and `schema.d.ts` must be regenerated after every API change (CI type-check catches drift).
- springdoc marks response fields optional, so UI code handles `undefined` on response fields.
- Multipart upload is a small hand-written helper (`web/src/api/client.ts`).
