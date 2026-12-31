import { expect, type Page } from '@playwright/test';

export const API = 'http://localhost:18080';
export const MAILHOG = 'http://localhost:8025';
export const OWNER = { email: 'e2e.owner@test.local', password: 'e2e-owner-pass-1' };

/** The newest 6-digit login code sent to this address (MailHog, dev only). */
export async function latestCode(email: string, after: number): Promise<string> {
  for (let i = 0; i < 40; i++) {
    const res = await fetch(`${MAILHOG}/api/v2/search?kind=to&query=${encodeURIComponent(email)}&limit=5`);
    const data = (await res.json()) as { items: { Created: string; Content: { Body: string } }[] };
    const fresh = data.items.filter((m) => Date.parse(m.Created) >= after);
    for (const m of fresh) {
      const body = m.Content.Body.replace(/=\r?\n/g, '');
      const code = /\b(\d{6})\b/.exec(body)?.[1];
      if (code) return code;
    }
    await new Promise((r) => setTimeout(r, 500));
  }
  throw new Error(`no login code for ${email}`);
}

/** API login (login + email code) for test setup. */
export async function apiLogin(login: string, password: string, email: string): Promise<string> {
  const deviceId = `e2e-setup-${Date.now()}`;
  const started = Date.now() - 1000;
  const first = await post('/api/v1/auth/login', { login, password, deviceId, clientType: 'MOBILE' });
  if (first.accessToken) return first.accessToken as string;
  const code = await latestCode(email, started);
  const done = await post('/api/v1/auth/otp/verify', { challengeId: first.otpChallengeId, code, deviceId, clientType: 'MOBILE' });
  return done.accessToken as string;
}

export const put = (path: string, body: unknown, token?: string) => send('PUT', path, body, token);
export const post = (path: string, body: unknown, token?: string) => send('POST', path, body, token);

async function send(method: string, path: string, body: unknown, token?: string): Promise<Record<string, unknown>> {
  const res = await fetch(`${API}${path}`, {
    method,
    headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: JSON.stringify(body),
  });
  const text = await res.text();
  if (!res.ok) throw new Error(`${path} → ${res.status} ${text}`);
  return text ? (JSON.parse(text) as Record<string, unknown>) : {};
}

/** Logs in on the web screen, reading the email code from MailHog. */
export async function uiLogin(page: Page, login: string, password: string, email: string) {
  await page.goto('/');
  const started = Date.now() - 1000;
  await page.getByLabel('Mobile number or email').fill(login);
  await page.getByLabel('Password').fill(password);
  await page.getByRole('button', { name: 'Log in' }).click();
  await page.getByLabel('Code').fill(await latestCode(email, started));
  await page.getByRole('button', { name: 'Verify' }).click();
  await expect(page.getByRole('button', { name: /^My account/ })).toBeVisible();
}
