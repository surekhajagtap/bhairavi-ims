import { afterEach, describe, expect, it, vi } from 'vitest';

import { mockApi, tokens } from '../test/mockApi';
import { api, unwrap } from './client';
import { session } from './session';

afterEach(() => {
  session.setAccessToken(null);
  vi.unstubAllGlobals();
});

describe('api client', () => {
  it('sends the bearer token and retries once after refreshing an expired token', async () => {
    session.setAccessToken('old');
    let refreshes = 0;
    const calls = mockApi({
      'GET /api/v1/users': ({ method }) => (method && calls.filter((c) => c.path === '/api/v1/users').length === 1 ? { status: 401, body: { code: 'UNAUTHENTICATED' } } : { body: [{ id: 'u1', name: 'A' }] }),
      'POST /api/v1/auth/refresh': () => {
        refreshes++;
        return { body: { ...tokens(), accessToken: 'new' } };
      },
    });

    const users = await unwrap(api.GET('/api/v1/users'));

    expect(users).toEqual([{ id: 'u1', name: 'A' }]);
    expect(refreshes).toBe(1);
    const userCalls = calls.filter((c) => c.path === '/api/v1/users');
    expect(userCalls.map((c) => c.auth)).toEqual(['Bearer old', 'Bearer new']);
  });

  it('shares one refresh between parallel 401s (refresh tokens rotate)', async () => {
    session.setAccessToken('old');
    let refreshes = 0;
    mockApi({
      'GET /api/v1/users': ({ method }) => (session.getAccessToken() === 'new' && method ? { body: [] } : { status: 401, body: {} }),
      'GET /api/v1/me': () => (session.getAccessToken() === 'new' ? { body: { id: 'me' } } : { status: 401, body: {} }),
      'POST /api/v1/auth/refresh': () => {
        refreshes++;
        return { body: { ...tokens(), accessToken: 'new' } };
      },
    });

    await Promise.all([unwrap(api.GET('/api/v1/users')), unwrap(api.GET('/api/v1/me'))]);
    expect(refreshes).toBe(1);
  });

  it('turns problem+json into ApiError with the stable code', async () => {
    mockApi({ 'GET /api/v1/me': { status: 403, body: { code: 'FORBIDDEN', detail: 'No' } } });
    await expect(unwrap(api.GET('/api/v1/me'))).rejects.toMatchObject({ status: 403, code: 'FORBIDDEN' });
  });

  it('clears the session when the refresh fails', async () => {
    session.setAccessToken('old');
    mockApi({
      'GET /api/v1/me': { status: 401, body: {} },
      'POST /api/v1/auth/refresh': { status: 401, body: { code: 'SESSION_EXPIRED' } },
    });
    await expect(unwrap(api.GET('/api/v1/me'))).rejects.toMatchObject({ status: 401 });
    expect(session.getAccessToken()).toBeNull();
  });
});
