import { vi } from 'vitest';

export type Handler = (req: { method: string; path: string; search: URLSearchParams; body: unknown }) =>
  | { status?: number; body?: unknown }
  | undefined;

/**
 * Replaces global fetch with a table of handlers keyed by "METHOD /path". Unmatched calls fail the test
 * loudly with a 599 so missing mocks are obvious. Returns the recorded calls.
 */
export function mockApi(routes: Record<string, Handler | { status?: number; body?: unknown }>) {
  const calls: { method: string; path: string; body: unknown; auth: string | null }[] = [];
  const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const request = input instanceof Request ? input : new Request(new URL(String(input), window.location.origin), init);
    const url = new URL(request.url);
    const text = request.method === 'GET' ? '' : await request.text();
    let body: unknown;
    try {
      body = text ? JSON.parse(text) : undefined;
    } catch {
      body = text;
    }
    calls.push({ method: request.method, path: url.pathname, body, auth: request.headers.get('Authorization') });
    const route = routes[`${request.method} ${url.pathname}`];
    const result = typeof route === 'function' ? route({ method: request.method, path: url.pathname, search: url.searchParams, body }) : route;
    if (!result) {
      return new Response(JSON.stringify({ code: 'NO_MOCK', detail: `No mock for ${request.method} ${url.pathname}` }), { status: 599 });
    }
    const status = result.status ?? 200;
    return new Response(status === 204 ? null : JSON.stringify(result.body ?? {}), {
      status,
      headers: { 'Content-Type': status >= 400 ? 'application/problem+json' : 'application/json' },
    });
  });
  vi.stubGlobal('fetch', fetchMock);
  return calls;
}

export const ownerMe = {
  id: '00000000-0000-7000-8000-000000000001',
  name: 'Owner',
  role: 'SUPER_ADMIN',
  permissions: [{ code: 'USER:VIEW', scope: 'ALL' }, { code: 'USER:CREATE', scope: 'ALL' }, { code: 'USER:PERMISSIONS', scope: 'ALL' }],
  menu: [
    { key: 'home', label: 'Home' },
    { key: 'users', label: 'Users and rights', requires: 'USER:VIEW' },
    { key: 'settings', label: 'Settings', requires: 'SETTINGS:VIEW' },
  ],
};

export const employeeMe = {
  id: '00000000-0000-7000-8000-000000000002',
  name: 'Asha',
  role: 'EMPLOYEE',
  permissions: [{ code: 'INVESTOR:VIEW', scope: 'OWN' }],
  menu: [
    { key: 'home', label: 'Home' },
    { key: 'investors', label: 'Investors', requires: 'INVESTOR:VIEW' },
  ],
};

export const tokens = (expiresInMs = 15 * 60 * 1000) => ({
  status: 'OK',
  accessToken: 'access-1',
  accessTokenExpiresAt: new Date(Date.now() + expiresInMs).toISOString(),
});
