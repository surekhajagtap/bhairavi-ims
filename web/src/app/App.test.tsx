import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { session } from '../api/session';
import { employeeMe, mockApi, ownerMe, tokens } from '../test/mockApi';
import { App } from './App';

function openAt(path: string) {
  window.history.pushState({}, '', path);
  return render(<App />);
}

afterEach(() => {
  session.setAccessToken(null);
  vi.unstubAllGlobals();
});

describe('login (AUTH-01, AUTH-02)', () => {
  it('asks for the email OTP on a new device, then shows the menu from the user rights', async () => {
    const calls = mockApi({
      'POST /api/v1/auth/refresh': { status: 401, body: { code: 'REFRESH_TOKEN_INVALID' } },
      'POST /api/v1/auth/login': { body: { status: 'OTP_REQUIRED', otpChallengeId: 'c-1', otpSentTo: 'o***@test.local' } },
      'POST /api/v1/auth/otp/verify': ({ body }) =>
        (body as { code: string }).code === '123456' ? { body: { ...tokens(), user: ownerMe } } : { status: 400, body: { code: 'OTP_INVALID' } },
    });
    const user = userEvent.setup();
    openAt('/users');

    await user.type(await screen.findByLabelText('Mobile number or email'), '9800000001');
    await user.type(screen.getByLabelText('Password'), 'owner-secret-1');
    await user.click(screen.getByRole('button', { name: 'Log in' }));

    expect(await screen.findByText('o***@test.local')).toBeInTheDocument();
    await user.type(screen.getByLabelText('Code'), '000000');
    await user.click(screen.getByRole('button', { name: 'Verify' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('That code is not correct.');

    await user.clear(screen.getByLabelText('Code'));
    await user.type(screen.getByLabelText('Code'), '123456');
    await user.click(screen.getByRole('button', { name: 'Verify' }));

    const nav = await screen.findByRole('navigation', { name: 'Main menu' });
    expect(within(nav).queryByText('Settings')).not.toBeInTheDocument(); // inside the closed submenu
    await user.click(within(nav).getByRole('button', { name: 'Admin' }));
    expect(within(nav).getByRole('link', { name: 'Users and rights' })).toHaveAttribute('aria-current', 'page');
    expect(within(nav).getByRole('link', { name: 'Settings' })).toBeInTheDocument();
    await user.keyboard('{Escape}');
    expect(within(nav).queryByRole('link', { name: 'Settings' })).not.toBeInTheDocument();

    const login = calls.find((c) => c.path === '/api/v1/auth/login')!;
    expect(login.body).toMatchObject({ login: '9800000001', clientType: 'WEB' });
    expect((login.body as { deviceId: string }).deviceId).toBe(localStorage.getItem('bh.deviceId'));
    expect(session.getAccessToken()).toBe('access-1');
  });

  it('shows a clear message for a wrong password', async () => {
    mockApi({
      'POST /api/v1/auth/refresh': { status: 401, body: {} },
      'POST /api/v1/auth/login': { status: 401, body: { code: 'INVALID_CREDENTIALS', detail: 'x' } },
    });
    const user = userEvent.setup();
    openAt('/');
    await user.type(await screen.findByLabelText('Mobile number or email'), 'someone');
    await user.type(screen.getByLabelText('Password'), 'wrong');
    await user.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Wrong mobile/email or password.');
  });
});

describe('show password', () => {
  it('shows the password only while asked, and hides it again when the form is sent', async () => {
    mockApi({
      'POST /api/v1/auth/refresh': { status: 401, body: {} },
      'POST /api/v1/auth/login': { status: 401, body: { code: 'INVALID_CREDENTIALS' } },
    });
    const user = userEvent.setup();
    openAt('/login');
    const password = await screen.findByLabelText('Password');
    expect(password).toHaveAttribute('type', 'password');
    await user.type(screen.getByLabelText('Mobile number or email'), 'someone');
    await user.type(password, 'secret-1');
    await user.click(screen.getByRole('button', { name: 'Show' }));
    expect(password).toHaveAttribute('type', 'text');
    await user.click(screen.getByRole('button', { name: 'Log in' }));
    expect(await screen.findByRole('alert')).toBeInTheDocument();
    expect(password).toHaveAttribute('type', 'password');
  });
});

describe('search in the top bar', () => {
  it('opens the investors list with the words typed', async () => {
    const searches: (string | null)[] = [];
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: employeeMe },
      'GET /api/v1/investors': ({ search }) => {
        searches.push(search.get('q'));
        return { body: { content: [], totalElements: 0 } };
      },
    });
    const user = userEvent.setup();
    openAt('/');
    await user.type(await screen.findByRole('searchbox', { name: /Search investors/ }), 'Sunita{Enter}');
    expect(await screen.findByPlaceholderText('Search name, customer no. or mobile')).toHaveValue('Sunita');
    expect(searches).toEqual(['Sunita']);
  });

  it('is not shown to a user who cannot see investors', async () => {
    mockApi({ 'POST /api/v1/auth/refresh': { body: tokens() }, 'GET /api/v1/me': { body: ownerMe } });
    openAt('/');
    expect(await screen.findByRole('navigation', { name: 'Main menu' })).toBeInTheDocument();
    expect(screen.queryByRole('searchbox')).not.toBeInTheDocument();
  });
});

describe('menus from rights (AUTH-03)', () => {
  it('restores the session from the refresh cookie and shows only the menus the employee has', async () => {
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: employeeMe },
    });
    openAt('/');
    const nav = await screen.findByRole('navigation', { name: 'Main menu' });
    const items = within(nav).getAllByRole('link').map((a) => a.textContent);
    expect(items).toEqual(['Home', 'Investors']);
    expect(screen.getByText('Welcome, Asha')).toBeInTheDocument();
  });

  it('blocks a page the user has no right to, even by typing the address', async () => {
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: employeeMe },
    });
    openAt('/settings');
    expect(await screen.findByText(/You do not have the right to open this page/)).toBeInTheDocument();
  });
});

describe('logout (AUTH-04)', () => {
  it('ends the session on the server and returns to login', async () => {
    const calls = mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: employeeMe },
      'POST /api/v1/auth/logout': { status: 204 },
    });
    const user = userEvent.setup();
    openAt('/');
    await user.click(await screen.findByRole('button', { name: 'My account, Asha' }));
    await user.click(await screen.findByRole('menuitem', { name: 'Log out' }));
    expect(await screen.findByLabelText('Mobile number or email')).toBeInTheDocument();
    expect(calls.some((c) => c.path === '/api/v1/auth/logout')).toBe(true);
    expect(session.getAccessToken()).toBeNull();
  });
});
