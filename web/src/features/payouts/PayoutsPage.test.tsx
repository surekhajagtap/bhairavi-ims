import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { session } from '../../api/session';
import { App } from '../../app/App';
import { mockApi, ownerMe, tokens } from '../../test/mockApi';

const P1 = '00000000-0000-7000-8000-0000000000f1';
const INV = '00000000-0000-7000-8000-0000000000f2';

const adminMe = {
  ...ownerMe,
  role: 'ADMIN',
  permissions: ['PAYOUT:VIEW', 'PAYOUT:MARK_PAID'].map((code) => ({ code, scope: 'ALL' })),
  menu: [
    { key: 'home', label: 'Home' },
    { key: 'payouts', label: 'Payouts', requires: 'PAYOUT:VIEW' },
  ],
};

const payout = (over: Record<string, unknown> = {}) => ({
  id: P1,
  investmentId: INV,
  refNo: 'MOIN001/2026',
  investor: { id: 'i1', customerNo: 'C0001', nameEn: 'Ramesh Patil' },
  seqNo: 3,
  dueDate: '2026-11-06',
  amount: 2_000_000,
  kind: 'RETURN',
  status: 'OVERDUE',
  daysOverdue: 4,
  ...over,
});

afterEach(() => {
  session.setAccessToken(null);
  vi.unstubAllGlobals();
});

describe('payouts (PAY-02, PAY-03)', () => {
  it('lists overdue payouts and marks one paid by PhonePe with the UTR', async () => {
    let paid: Record<string, unknown> | null = null;
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: adminMe },
      'GET /api/v1/payouts': ({ search }) => {
        const due = search.get('due');
        const rows = due === 'OVERDUE' && !paid ? [payout()] : [];
        return { body: { content: rows, totalElements: rows.length, page: 0, size: 50, totalPages: 1 } };
      },
      [`POST /api/v1/payouts/${P1}/paid`]: ({ body }) => {
        paid = body as Record<string, unknown>;
        return { body: payout({ status: 'PAID', paidOn: '2026-12-10', paidMode: 'PHONEPE', paidRef: 'T1234', daysOverdue: 0 }) };
      },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', '/payouts?due=OVERDUE');
    render(<App />);

    expect(await screen.findByText('Overdue 4 days')).toBeInTheDocument();
    expect(screen.getByText(/Still to pay in this list/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Mark paid' }));
    const dialog = screen.getByRole('dialog');
    expect(within(dialog).getByText('₹20,000.00')).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Mark paid' }));
    expect(within(dialog).getByText('Enter the UTR / transaction number')).toBeInTheDocument();
    await user.type(within(dialog).getByLabelText(/UTR/), 'T1234');
    await user.click(within(dialog).getByRole('button', { name: 'Mark paid' }));

    expect(await screen.findByText(/marked paid/)).toBeInTheDocument();
    expect(paid).toMatchObject({ mode: 'PHONEPE', ref: 'T1234' });
    expect(await screen.findByText('Nothing overdue. Well done!')).toBeInTheDocument();
  });

  it('cash needs no reference', async () => {
    let paid: Record<string, unknown> | null = null;
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: adminMe },
      'GET /api/v1/payouts': ({ search }) => ({
        body: { content: search.get('due') === 'TODAY' ? [payout({ status: 'DUE', daysOverdue: 0 })] : [], totalElements: 1 },
      }),
      [`POST /api/v1/payouts/${P1}/paid`]: ({ body }) => {
        paid = body as Record<string, unknown>;
        return { body: payout({ status: 'PAID' }) };
      },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', '/payouts');
    render(<App />);
    await user.click(await screen.findByRole('button', { name: 'Mark paid' }));
    const dialog = screen.getByRole('dialog');
    await user.click(within(dialog).getByLabelText(/Paid by/));
    await user.click(await screen.findByRole('option', { name: 'Cash' }));
    await user.click(within(dialog).getByRole('button', { name: 'Mark paid' }));
    await vi.waitFor(() => expect(paid).toMatchObject({ mode: 'CASH' }));
    expect(paid).not.toHaveProperty('ref');
  });
});
