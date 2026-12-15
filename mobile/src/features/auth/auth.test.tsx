import { fireEvent, render, screen } from '@testing-library/react-native';

import { session as memorySession } from '../../api/session';
import { Providers } from '../../providers/Providers';
import { employee, mockApi, secureStore, session } from '../../test/mockApi';
import { HomeScreen } from '../home/HomeScreen';
import { StartupScreen } from './AuthGate';
import { useAuth } from './AuthProvider';
import { LoginScreen } from './LoginScreen';

/** Same switch as app/_layout.tsx, without the router. */
function Gate() {
  const { status } = useAuth();
  if (status === 'authenticated') return <HomeScreen />;
  if (status === 'anonymous') return <LoginScreen />;
  return <StartupScreen />;
}

const renderApp = () => render(<Providers><Gate /></Providers>);

afterEach(() => memorySession.setAccessToken(null));

describe('mobile login (AUTH-01, AUTH-04)', () => {
  it('logs in with the email code on a new phone and keeps the refresh token in secure storage', async () => {
    const calls = mockApi({
      'POST /api/v1/auth/login': { body: { status: 'OTP_REQUIRED', otpChallengeId: 'c-1', otpSentTo: 'a***@test.local' } },
      'POST /api/v1/auth/otp/verify': ({ body }) =>
        (body as { code: string }).code === '123456'
          ? { body: { ...session('refresh-1'), user: employee } }
          : { status: 400, body: { code: 'OTP_INVALID' } },
    });
    await renderApp();

    await fireEvent.changeText(await screen.findByLabelText('Mobile or email'), '9800000002');
    await fireEvent.changeText(screen.getByLabelText('Password'), 'asha-secret-1');
    await fireEvent.press(screen.getByRole('button', { name: 'Log in' }));

    expect(await screen.findByText(/a\*\*\*@test\.local/)).toBeOnTheScreen();
    await fireEvent.changeText(screen.getByLabelText('Code'), '000000');
    await fireEvent.press(screen.getByRole('button', { name: 'Verify' }));
    expect(await screen.findByText('That code is not correct.')).toBeOnTheScreen();

    await fireEvent.changeText(screen.getByLabelText('Code'), '123456');
    await fireEvent.press(screen.getByRole('button', { name: 'Verify' }));

    expect(await screen.findByText('Welcome, Asha Patil')).toBeOnTheScreen();
    expect(screen.getByText('Employee')).toBeOnTheScreen();
    expect(secureStore().get('bh.refreshToken')).toBe('refresh-1');
    const login = calls.find((c) => c.path === '/api/v1/auth/login')!;
    expect(login.body).toMatchObject({ login: '9800000002', clientType: 'MOBILE' });
    expect((login.body as { deviceId: string }).deviceId).toBe(secureStore().get('bh.deviceId'));
  });

  it('validates the form before calling the server', async () => {
    const calls = mockApi({});
    await renderApp();
    await fireEvent.press(await screen.findByRole('button', { name: 'Log in' }));
    expect(await screen.findByText('Enter your mobile number or email')).toBeOnTheScreen();
    expect(calls).toHaveLength(0);
  });

  it('restores the session on app start from the stored refresh token and stores the rotated one', async () => {
    secureStore().set('bh.refreshToken', 'refresh-old');
    const calls = mockApi({
      'POST /api/v1/auth/refresh': ({ body }) =>
        (body as { refreshToken: string }).refreshToken === 'refresh-old' ? { body: session('refresh-new') } : { status: 401 },
      'GET /api/v1/me': { body: employee },
    });
    await renderApp();
    expect(await screen.findByText('Welcome, Asha Patil')).toBeOnTheScreen();
    expect(secureStore().get('bh.refreshToken')).toBe('refresh-new');
    expect(calls.find((c) => c.path === '/api/v1/me')!.auth).toBe('Bearer access-1');
  });

  it('goes to login and forgets the token when the server rejects it (expired, revoked, deactivated)', async () => {
    secureStore().set('bh.refreshToken', 'refresh-old');
    mockApi({ 'POST /api/v1/auth/refresh': { status: 401, body: { code: 'SESSION_EXPIRED' } } });
    await renderApp();
    expect(await screen.findByLabelText('Mobile or email')).toBeOnTheScreen();
    expect(secureStore().has('bh.refreshToken')).toBe(false);
  });

  it('keeps the saved session and offers a retry when the server cannot be reached', async () => {
    secureStore().set('bh.refreshToken', 'refresh-old');
    globalThis.fetch = jest.fn(async () => {
      throw new TypeError('Network request failed');
    }) as typeof fetch;
    await renderApp();
    expect(await screen.findByRole('button', { name: 'Try again' })).toBeOnTheScreen();
    expect(secureStore().get('bh.refreshToken')).toBe('refresh-old');

    mockApi({ 'POST /api/v1/auth/refresh': { body: session('refresh-new') }, 'GET /api/v1/me': { body: employee } });
    await fireEvent.press(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByText('Welcome, Asha Patil')).toBeOnTheScreen();
  });

  it('logs out: revokes the token on the server and clears secure storage', async () => {
    secureStore().set('bh.refreshToken', 'refresh-old');
    const calls = mockApi({
      'POST /api/v1/auth/refresh': { body: session('refresh-new') },
      'GET /api/v1/me': { body: employee },
      'POST /api/v1/auth/logout': { status: 204 },
    });
    await renderApp();
    await fireEvent.press(await screen.findByRole('button', { name: 'Log out' }));
    expect(await screen.findByLabelText('Mobile or email')).toBeOnTheScreen();
    expect(calls.find((c) => c.path === '/api/v1/auth/logout')!.body).toEqual({ refreshToken: 'refresh-new' });
    expect(secureStore().has('bh.refreshToken')).toBe(false);
  });
});
