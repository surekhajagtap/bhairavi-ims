import { createApiClient, unwrap, type Middleware, type Schemas } from '@bhairavi/api-client';

import { randomUuid } from '../lib/uuid';

import { session } from './session';

export { unwrap };
export type { Schemas };

const AUTH_PATHS = ['/api/v1/auth/login', '/api/v1/auth/otp/verify', '/api/v1/auth/refresh', '/api/v1/auth/logout'];

let refreshing: Promise<boolean> | null = null;

/**
 * Exchanges the refresh cookie for a new access token. Concurrent callers share one request, because
 * refresh tokens rotate and a second parallel refresh would look like token reuse to the server.
 */
export function refreshAccessToken(): Promise<boolean> {
  refreshing ??= (async () => {
    try {
      const res = await fetch('/api/v1/auth/refresh', {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json' },
        body: '{}',
      });
      if (!res.ok) {
        session.setAccessToken(null);
        return false;
      }
      const body = (await res.json()) as Schemas['LoginResponse'];
      session.setAccessToken(body.accessToken ?? null, body.accessTokenExpiresAt);
      return Boolean(body.accessToken);
    } catch {
      return false;
    } finally {
      refreshing = null;
    }
  })();
  return refreshing;
}

// Requests are cloned before sending so a 401 can be retried once with a fresh token.
const pending = new WeakMap<Request, Request>();

const authMiddleware: Middleware = {
  onRequest({ request, schemaPath }) {
    const token = session.getAccessToken();
    if (token && !AUTH_PATHS.includes(schemaPath)) {
      request.headers.set('Authorization', `Bearer ${token}`);
    }
    request.headers.set('X-Request-Id', randomUuid());
    pending.set(request, request.clone());
    return request;
  },
  async onResponse({ request, response, schemaPath }) {
    if (response.status !== 401 || AUTH_PATHS.includes(schemaPath)) {
      return response;
    }
    const retry = pending.get(request);
    if (!retry || !(await refreshAccessToken())) {
      return response;
    }
    retry.headers.set('Authorization', `Bearer ${session.getAccessToken()}`);
    return fetch(retry);
  },
};

// Absolute base URL: the API is served from the same origin (Vite proxy in dev, Caddy in production).
export const api = createApiClient({ baseUrl: window.location.origin, middleware: [authMiddleware] });

/**
 * Bearer-authenticated multipart upload (openapi-fetch does not type multipart bodies well). By default to
 * POST /api/v1/files; feature endpoints (e.g. investor documents) pass their own path and form fields.
 */
export async function uploadFile(
  file: File,
  options: { path?: string; fields?: Record<string, string> } = {},
): Promise<Schemas['FileInfo']> {
  const send = () => {
    const form = new FormData();
    form.append('file', file);
    Object.entries(options.fields ?? {}).forEach(([k, v]) => form.append(k, v));
    return fetch(options.path ?? '/api/v1/files', {
      method: 'POST',
      credentials: 'include',
      headers: { Authorization: `Bearer ${session.getAccessToken() ?? ''}` },
      body: form,
    });
  };
  let res = await send();
  if (res.status === 401 && (await refreshAccessToken())) {
    res = await send();
  }
  return unwrap(Promise.resolve({ data: res.ok ? await res.json() : undefined, error: res.ok ? undefined : await res.json().catch(() => ({})), response: res }));
}

/** Fetches a file from the API with the access token; returns its bytes and the server's file name. */
export async function fetchFile(path: string, fallbackName: string): Promise<{ blob: Blob; name: string }> {
  const send = () =>
    fetch(path, { credentials: 'include', headers: { Authorization: `Bearer ${session.getAccessToken() ?? ''}` } });
  let res = await send();
  if (res.status === 401 && (await refreshAccessToken())) {
    res = await send();
  }
  if (!res.ok) {
    await unwrap(Promise.resolve({ data: undefined, error: await res.json().catch(() => ({})), response: res }));
  }
  const name = /filename="?([^";]+)"?/.exec(res.headers.get('Content-Disposition') ?? '')?.[1] ?? fallbackName;
  return { blob: await res.blob(), name };
}

/** Downloads a file from the API with the access token (e.g. the Excel cheque register) and saves it. */
export async function downloadFile(path: string, fallbackName: string): Promise<void> {
  const { blob, name } = await fetchFile(path, fallbackName);
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = name;
  a.click();
  setTimeout(() => URL.revokeObjectURL(url), 10_000);
}
