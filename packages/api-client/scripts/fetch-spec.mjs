// Downloads the OpenAPI spec from a running backend (default http://localhost:8080).
import { writeFile } from 'node:fs/promises';

const base = process.env.API_URL ?? 'http://localhost:8080';
const res = await fetch(`${base}/api/docs/openapi.json`);
if (!res.ok) {
  console.error(`Could not fetch the spec from ${base} (HTTP ${res.status}). Is the backend running?`);
  process.exit(1);
}
const spec = await res.json();
await writeFile(new URL('../openapi.json', import.meta.url), JSON.stringify(spec, null, 2) + '\n');
console.log(`Saved openapi.json (${Object.keys(spec.paths ?? {}).length} paths)`);
