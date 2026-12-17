import { session as memorySession } from '../../api/session';
import { mockApi } from '../../test/mockApi';
import { registerForPush } from './push';

type Push = { environment: string; permission: string; token: string };
const push = () => (globalThis as unknown as { __mockPush: Push }).__mockPush;

beforeEach(() => {
  memorySession.setAccessToken('access-1');
  Object.assign(push(), { environment: 'standalone', permission: 'granted', token: 'fcm-token-1' });
});
afterEach(() => memorySession.setAccessToken(null));

describe('phone push registration (NTF-01)', () => {
  it('sends the phone token to the server', async () => {
    const calls = mockApi({ 'POST /api/v1/devices': { status: 204 } });
    expect(await registerForPush()).toBe('registered');
    expect(calls.find((c) => c.path === '/api/v1/devices')?.body).toEqual({ token: 'fcm-token-1', platform: 'ANDROID' });
  });

  it('does nothing in Expo Go (push needs the installed app)', async () => {
    push().environment = 'storeClient';
    const calls = mockApi({});
    expect(await registerForPush()).toBe('expo-go');
    expect(calls).toHaveLength(0);
  });

  it('respects a "no" to notifications', async () => {
    push().permission = 'denied';
    const calls = mockApi({});
    expect(await registerForPush()).toBe('denied');
    expect(calls).toHaveLength(0);
  });
});
