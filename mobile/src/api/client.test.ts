import { mockApi, secureStore, session } from '../test/mockApi';
import { api, unwrap } from './client';
import { session as memorySession } from './session';

afterEach(() => memorySession.setAccessToken(null));

describe('mobile api client', () => {
  it('refreshes once and retries when the access token has expired', async () => {
    memorySession.setAccessToken('old');
    secureStore().set('bh.refreshToken', 'r1');
    let refreshes = 0;
    const calls = mockApi({
      'GET /api/v1/me': () => (memorySession.getAccessToken() === 'access-2' ? { body: { id: 'me' } } : { status: 401, body: {} }),
      'POST /api/v1/auth/refresh': () => {
        refreshes++;
        return { body: session('r2', 'access-2') };
      },
    });
    await Promise.all([unwrap(api.GET('/api/v1/me')), unwrap(api.GET('/api/v1/me'))]);
    expect(refreshes).toBe(1);
    expect(secureStore().get('bh.refreshToken')).toBe('r2');
    expect(calls.filter((c) => c.path === '/api/v1/me').map((c) => c.auth)).toContain('Bearer access-2');
  });
});
