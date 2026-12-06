import { createApiClient, unwrap, type Middleware, type Schemas } from '@bhairavi/api-client';

import { API_URL } from './config';
import { session } from './session';
import { tokenStore } from './tokenStore';

export { unwrap };
export type { Schemas };

const AUTH_PATHS = ['/api/v1/auth/login', '/api/v1/auth/otp/verify', '/api/v1/auth/refresh', '/api/v1/auth/logout'];

export type RefreshResult = 'ok' | 'invalid' | 'network';

let refreshing: Promise<RefreshResult> | null = null;

/**
 * Exchanges the stored refresh token for new tokens and stores the rotated refresh token.
 * Parallel callers share one request: a second refresh with the old token would look like token
 * reuse to the server, which then ends every session of the user.
 */
export function refreshAccessToken(): Promise<RefreshResult> {
  refreshing ??= (async () => {
    try {
      const refreshToken = await tokenStore.getRefreshToken();
      if (!refreshToken) {
        session.setAccessToken(null);
        return 'invalid';
      }
      const res = await fetch(`${API_URL}/api/v1/auth/refresh`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ refreshToken }),
      });
      if (!res.ok) {
        // 401 means the token is expired, revoked or the user was deactivated: forget it.
        if (res.status === 401) {
          await tokenStore.setRefreshToken(null);
          session.setAccessToken(null);
          return 'invalid';
        }
        return 'network';
      }
      const body = (await res.json()) as Schemas['LoginResponse'];
      await tokenStore.setRefreshToken(body.refreshToken);
      session.setAccessToken(body.accessToken ?? null);
      return body.accessToken ? 'ok' : 'invalid';
    } catch {
      // Network error (no Wi-Fi, server down): keep the stored token so the user can retry.
      return 'network';
    } finally {
      refreshing = null;
    }
  })();
  return refreshing;
}

const pending = new WeakMap<Request, Request>();

const authMiddleware: Middleware = {
  onRequest({ request, schemaPath }) {
    const token = session.getAccessToken();
    if (token && !AUTH_PATHS.includes(schemaPath)) {
      request.headers.set('Authorization', `Bearer ${token}`);
    }
    pending.set(request, request.clone());
    return request;
  },
  async onResponse({ request, response, schemaPath }) {
    if (response.status !== 401 || AUTH_PATHS.includes(schemaPath)) {
      return response;
    }
    const retry = pending.get(request);
    if (!retry || (await refreshAccessToken()) !== 'ok') {
      return response;
    }
    retry.headers.set('Authorization', `Bearer ${session.getAccessToken()}`);
    return fetch(retry);
  },
};

export const api = createApiClient({ baseUrl: API_URL, middleware: [authMiddleware] });
