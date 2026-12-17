#!/usr/bin/env node
// DEV / TEST ONLY: sends a realistic fake day of phone locations for one employee, so the route screen can be seen
// without the installed app. It works like a phone (normal login + email code from MailHog) and refuses any server that
// is not this computer or the office network.
//
//   node infra/scripts/simulate-route.mjs --login 9822012345 --password <their password> --email asha@example.com
//   options: --date 2026-12-15 (default: the last working day before today)  --api http://localhost:8080
//            --db-container bhairavi-dev-postgres-1   --no-checkin
//
// Location is kept only while the person is present (checked in, or on an outside-office to-do). A past day cannot be
// checked in through the app, so the script marks the person present 08:25–18:05 that day directly in the LOCAL dev
// database (docker exec … psql; needs Docker – run it with: sg docker -c "node infra/scripts/simulate-route.mjs …").
// It never touches a day that already has attendance. With --no-checkin you can see the points being refused.
//
// The day (approximate places): office at Lohoner 08:30, drive to Deola, stop at the bank, location OFF for about
// 1 h 20 min, drive to Nashik (College Road), stop, drive back, office until 18:00. A point every 15 minutes.
import { execFileSync } from 'node:child_process';
import { randomUUID } from 'node:crypto';

const args = Object.fromEntries(process.argv.slice(2).map((a, i, all) => (a.startsWith('--') ? [a.slice(2), all[i + 1]?.startsWith('--') ? true : all[i + 1] ?? true] : null)).filter(Boolean));
const API = (args.api ?? 'http://localhost:8080').replace(/\/+$/, '');
const MAILHOG = args.mailhog ?? 'http://localhost:8025';
if (!/^http:\/\/(localhost|127\.0\.0\.1|192\.168\.\d+\.\d+)(:\d+)?$/.test(API)) {
  console.error(`Refused: ${API} is not a test server on this computer or the office network.`);
  process.exit(1);
}
for (const k of ['login', 'password', 'email']) {
  if (!args[k]) {
    console.error('Usage: node infra/scripts/simulate-route.mjs --login <mobile> --password <password> --email <email> [--date yyyy-mm-dd]');
    process.exit(1);
  }
}

const OFFICE = [20.5483, 74.2214]; // Lohoner (approximate)
const DEOLA = [20.5046, 74.1394]; // Deola bank (approximate)
const NASHIK = [20.0063, 73.7576]; // Nashik, College Road (approximate)

/** The last working day before today (a full day in the past; the server refuses future times). */
function day() {
  if (args.date) return args.date;
  const ist = new Date(Date.now() + 330 * 60_000);
  do ist.setUTCDate(ist.getUTCDate() - 1); while (ist.getUTCDay() === 0); // Sunday is the weekly off
  return ist.toISOString().slice(0, 10);
}
const at = (date, hhmm) => new Date(`${date}T${hhmm}:00+05:30`);
const jitter = (p, m = 25) => [p[0] + ((Math.random() - 0.5) * m) / 111_000, p[1] + ((Math.random() - 0.5) * m) / 105_000];
const between = (a, b, f) => [a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f];

function plan(date) {
  const pts = [];
  const add = (time, p, acc = 10) => pts.push({ recordedAt: time.toISOString(), lat: +p[0].toFixed(6), lng: +p[1].toFixed(6), accuracyM: acc, mocked: false, source: 'BACKGROUND' });
  const stay = (from, to, place) => { for (let t = at(date, from); t <= at(date, to); t = new Date(t.getTime() + 15 * 60_000)) add(t, jitter(place)); };
  const travel = (from, to, a, b) => {
    const start = at(date, from).getTime();
    const end = at(date, to).getTime();
    for (let t = start + 15 * 60_000; t < end; t += 15 * 60_000) add(new Date(t), jitter(between(a, b, (t - start) / (end - start)), 80), 25);
  };
  stay('08:30', '09:00', OFFICE);
  travel('09:00', '09:45', OFFICE, DEOLA);
  stay('09:45', '10:45', DEOLA);
  // 10:45 – 12:05: no location (phone off / location blocked) → shown as a gap
  travel('12:00', '13:30', DEOLA, NASHIK);
  stay('13:30', '15:00', NASHIK);
  travel('15:00', '17:15', NASHIK, OFFICE);
  stay('17:15', '18:00', OFFICE);
  return pts;
}

/** Marks the person present on that past day in the local dev database, unless attendance exists already. */
function markPresent(userId, date) {
  if (!/^[0-9a-f-]{36}$/.test(userId) || !/^\d{4}-\d{2}-\d{2}$/.test(date)) throw new Error('Bad user or date');
  const container = args['db-container'] ?? 'bhairavi-dev-postgres-1';
  const sql = `insert into attendance (id, user_id, work_date, status, in_at, out_at, worked_min)
    select gen_random_uuid(), '${userId}', '${date}', 'PRESENT', '${date}T08:25:00+05:30', '${date}T18:05:00+05:30', 580
    where not exists (select 1 from attendance where user_id = '${userId}' and work_date = '${date}')`;
  const out = execFileSync('docker', ['exec', container, 'sh', '-c', 'psql -q -U "$POSTGRES_USER" -d "$POSTGRES_DB" -v ON_ERROR_STOP=1 -c "$0"', sql], { encoding: 'utf8' });
  console.log(`Marked present on ${date} (08:25–18:05) in the local dev database${out.trim() ? `: ${out.trim()}` : ''}.`);
}

async function call(method, path, body, token) {
  const res = await fetch(API + path, { method, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) }, body: body ? JSON.stringify(body) : undefined });
  const text = await res.text();
  if (!res.ok) throw new Error(`${method} ${path} → ${res.status} ${text}`);
  return text ? JSON.parse(text) : {};
}

async function code(email, after) {
  for (let i = 0; i < 40; i++) {
    const r = await (await fetch(`${MAILHOG}/api/v2/search?kind=to&query=${encodeURIComponent(email)}&limit=5`)).json();
    for (const m of r.items.filter((x) => Date.parse(x.Created) >= after)) {
      const c = /\b(\d{6})\b/.exec(m.Content.Body.replace(/=\r?\n/g, ''))?.[1];
      if (c) return c;
    }
    await new Promise((ok) => setTimeout(ok, 500));
  }
  throw new Error('No login code arrived in MailHog (http://localhost:8025).');
}

const deviceId = `route-simulator-${randomUUID()}`;
const started = Date.now() - 1000;
let login = await call('POST', '/api/v1/auth/login', { login: args.login, password: args.password, deviceId, clientType: 'MOBILE' });
if (!login.accessToken) {
  login = await call('POST', '/api/v1/auth/otp/verify', { challengeId: login.otpChallengeId, code: await code(args.email, started), deviceId, clientType: 'MOBILE' });
}
const token = login.accessToken;
await call('POST', '/api/v1/tracking/consent', { version: 'simulator' }, token);
const date = day();
if (!('no-checkin' in args)) markPresent((await call('GET', '/api/v1/me', null, token)).id, date);
const result = await call('POST', '/api/v1/tracking/points', { points: plan(date) }, token);
console.log(`Sent a fake day for ${date}: ${result.saved} points saved, ${result.skipped} outside the allowed time.`);
console.log('Now open the web app as Admin → Attendance → Day → pick that date → "Route" on that person.');
