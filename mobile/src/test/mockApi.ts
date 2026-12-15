type Reply = { status?: number; body?: unknown };
type Handler = (req: { body: unknown }) => Reply;

/** Replaces fetch with a table of "METHOD /path" handlers; records every call. */
export function mockApi(routes: Record<string, Reply | Handler>) {
  const calls: { method: string; path: string; body: unknown; auth: string | null }[] = [];
  globalThis.fetch = jest.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const request = input instanceof Request ? input : new Request(String(input), init);
    const url = new URL(request.url);
    const text = await request.text();
    let body: unknown;
    try {
      body = text ? JSON.parse(text) : undefined;
    } catch {
      body = text; // multipart uploads
    }
    calls.push({ method: request.method, path: url.pathname, body, auth: request.headers.get('Authorization') });
    const route = routes[`${request.method} ${url.pathname}`];
    const reply = typeof route === 'function' ? route({ body }) : route;
    if (!reply) return new Response(JSON.stringify({ code: 'NO_MOCK' }), { status: 599 });
    const status = reply.status ?? 200;
    return new Response(status === 204 ? null : JSON.stringify(reply.body ?? {}), {
      status,
      headers: { 'Content-Type': 'application/json' },
    });
  }) as typeof fetch;
  return calls;
}

export const secureStore = () => (globalThis as unknown as { __secureStore: Map<string, string> }).__secureStore;

export const employee = {
  id: '00000000-0000-7000-8000-000000000002',
  name: 'Asha Patil',
  role: 'EMPLOYEE',
  mobile: '9800000002',
  email: 'asha@test.local',
  permissions: [],
  menu: [{ key: 'home', label: 'Home' }],
};

export const session = (refreshToken: string, accessToken = 'access-1') => ({
  status: 'OK',
  accessToken,
  accessTokenExpiresAt: new Date(Date.now() + 15 * 60 * 1000).toISOString(),
  refreshToken,
  refreshTokenExpiresAt: new Date(Date.now() + 90 * 86400 * 1000).toISOString(),
});
