import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { session } from '../../api/session';
import { App } from '../../app/App';
import { mockApi, ownerMe, tokens } from '../../test/mockApi';

const A1 = '00000000-0000-7000-8000-0000000000a1';
const INV = '00000000-0000-7000-8000-0000000000a2';
const me = { ...ownerMe, permissions: [...ownerMe.permissions, { code: 'NOTIFICATION:VIEW', scope: 'ALL' }, { code: 'INVESTMENT:VIEW', scope: 'ALL' }] };

afterEach(() => {
  session.setAccessToken(null);
  vi.unstubAllGlobals();
});

describe('alert bell (NTF-01)', () => {
  it('shows the unread count, opens the alert and marks it read', async () => {
    let read: unknown = null;
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: me },
      'GET /api/v1/notifications/unread-count': () => ({ body: { unread: read ? 0 : 1 } }),
      'GET /api/v1/notifications': {
        body: {
          unread: 1,
          items: [{ id: A1, event: 'INVESTMENT_APPROVAL_WAITING', title: 'Please check and approve: Ramesh Patil (C0001)', body: 'Asha added a new investment.', message: 'Asha added a new investment. Please check it and approve it.', deepLink: `/investments/${INV}`, critical: false, createdAt: '2026-12-10T05:00:00Z' }],
        },
      },
      'POST /api/v1/notifications/read': ({ body }) => {
        read = body;
        return { body: { marked: 1 } };
      },
      [`GET /api/v1/investments/${INV}`]: { status: 404, body: { code: 'INVESTMENT_NOT_FOUND' } },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', '/');
    render(<App />);
    await user.click(await screen.findByRole('button', { name: 'Alerts, 1 new' }));
    await user.click(await screen.findByText(/Please check and approve/));
    await vi.waitFor(() => expect(read).toEqual({ ids: [A1] }));
    expect(window.location.pathname).toBe(`/investments/${INV}`);
  });

  it('lists several payouts one per line with the total', async () => {
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: me },
      'GET /api/v1/notifications/unread-count': { body: { unread: 1 } },
      'GET /api/v1/notifications': {
        body: {
          unread: 1,
          items: [
            {
              id: A1,
              event: 'PAYOUT_DUE',
              title: '2 payments due on Saturday, 9 Jan 2027',
              message: 'Please pay these 2 investors on Saturday, 9 Jan 2027:',
              lines: [
                { who: 'Ramesh Patil (C0001)', detail: 'Note No. MOIN001/2027', amountPaise: 2_000_000, link: '/investments/a' },
                { who: 'Sunita More (C0002)', detail: 'Note No. MOIN002/2027', amountPaise: 1_500_000, link: '/investments/b' },
              ],
              totalPaise: 3_500_000,
              deepLink: '/payouts?due=WEEK',
              critical: false,
              createdAt: '2026-12-10T05:00:00Z',
            },
          ],
        },
      },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', '/');
    render(<App />);
    await user.click(await screen.findByRole('button', { name: 'Alerts, 1 new' }));
    const items = await screen.findByLabelText('Items');
    expect(within(items).getByText('Ramesh Patil (C0001)')).toBeInTheDocument();
    expect(within(items).getByText('Sunita More (C0002)')).toBeInTheDocument();
    expect(within(items).getByText('Note No. MOIN002/2027')).toBeInTheDocument();
    expect(within(items).getByText('₹20,000.00')).toBeInTheDocument();
    expect(within(items).getByText('₹35,000.00')).toBeInTheDocument();
  });
});
