import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { session } from '../../api/session';
import { App } from '../../app/App';
import { mockApi, ownerMe, tokens } from '../../test/mockApi';

const NEW_ID = '00000000-0000-7000-8000-0000000000aa';

afterEach(() => {
  session.setAccessToken(null);
  vi.unstubAllGlobals();
});

describe('users and rights screens (AUTH-03)', () => {
  it('creates an employee and opens their rights with the role defaults ticked', async () => {
    let created: Record<string, unknown> | null = null;
    const calls = mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: ownerMe },
      'GET /api/v1/users': () => ({ body: created ? [{ ...created, id: NEW_ID, active: true }] : [] }),
      'POST /api/v1/users': ({ body }) => {
        created = body as Record<string, unknown>;
        return { body: { ...created, id: NEW_ID, active: true, password: undefined } };
      },
      [`GET /api/v1/users/${NEW_ID}`]: () => ({
        body: {
          user: { ...created, id: NEW_ID, active: true },
          permissions: [
            { code: 'INVESTOR:VIEW', module: 'Investors', label: 'See investors', scoped: true, maxScope: 'OWN', defaultOn: true, granted: true, scope: 'OWN' },
            { code: 'TASK:VIEW', module: 'To-dos', label: 'See to-dos', scoped: true, maxScope: 'OWN', defaultOn: true, granted: true, scope: 'OWN' },
          ],
        },
      }),
      [`PUT /api/v1/users/${NEW_ID}/permissions`]: ({ body }) => ({
        body: {
          user: { ...created, id: NEW_ID, active: true },
          permissions: [
            { code: 'INVESTOR:VIEW', module: 'Investors', label: 'See investors', scoped: true, maxScope: 'OWN', defaultOn: true, granted: true, scope: 'OWN' },
            { code: 'TASK:VIEW', module: 'To-dos', label: 'See to-dos', scoped: true, maxScope: 'OWN', defaultOn: true, granted: (body as { permissions: unknown[] }).permissions.length > 1 },
          ],
        },
      }),
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', '/users');
    render(<App />);

    await user.click(await screen.findByRole('button', { name: 'New user' }));
    const dialog = screen.getByRole('dialog');
    await user.type(within(dialog).getByLabelText('Name'), 'Asha Patil');
    await user.type(within(dialog).getByLabelText('Mobile'), '98000 00002');
    await user.type(within(dialog).getByLabelText('Email'), 'asha@test.local');
    await user.type(within(dialog).getByLabelText('First password'), 'asha-secret-1');
    await user.click(within(dialog).getByRole('button', { name: 'Create' }));

    expect(await screen.findByRole('heading', { name: 'Asha Patil' })).toBeInTheDocument();
    expect(created).toMatchObject({ name: 'Asha Patil', mobile: '98000 00002', email: 'asha@test.local', role: 'EMPLOYEE' });

    // Untick one right and save: only the remaining right is sent.
    await user.click(await screen.findByRole('checkbox', { name: 'See to-dos' }));
    await user.click(screen.getByRole('button', { name: 'Save rights' }));
    const put = calls.find((c) => c.method === 'PUT')!;
    expect(put.body).toEqual({ permissions: [{ code: 'INVESTOR:VIEW', scope: 'OWN' }] });
  });

  it('shows field errors before sending an invalid user', async () => {
    const calls = mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: ownerMe },
      'GET /api/v1/users': { body: [] },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', '/users');
    render(<App />);
    await user.click(await screen.findByRole('button', { name: 'New user' }));
    const dialog = screen.getByRole('dialog');
    await user.type(within(dialog).getByLabelText('Mobile'), '12345');
    await user.click(within(dialog).getByRole('button', { name: 'Create' }));
    expect(await within(dialog).findByText('Enter a 10-digit mobile number')).toBeInTheDocument();
    expect(within(dialog).getByText('At least 8 characters')).toBeInTheDocument();
    expect(calls.some((c) => c.method === 'POST' && c.path === '/api/v1/users')).toBe(false);
  });
});
