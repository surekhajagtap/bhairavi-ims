import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { session } from '../../api/session';
import { App } from '../../app/App';
import { mockApi, ownerMe, tokens } from '../../test/mockApi';

const ACC = '00000000-0000-7000-8000-0000000000d1';
const BOOK = '00000000-0000-7000-8000-0000000000d2';
const LEAF = '00000000-0000-7000-8000-0000000000d3';

const adminMe = {
  ...ownerMe,
  role: 'ADMIN',
  permissions: ['CHEQUE:VIEW', 'CHEQUE:MANAGE', 'CHEQUE:ISSUE', 'CHEQUE:EDIT', 'CHEQUE:EXPORT'].map((code) => ({ code, scope: 'ALL' })),
  menu: [
    { key: 'home', label: 'Home' },
    { key: 'cheques', label: 'Cheque register', requires: 'CHEQUE:VIEW' },
  ],
};

const account = { id: ACC, bank: 'SBI', branch: 'Lohoner', accountNo: 'XXXXXXX1234', ifsc: 'SBIN0001234', active: true, label: 'SBI · XXXXXXX1234' };
const book = (available: number) => ({ id: BOOK, bankAccountId: ACC, bankLabel: account.label, firstNo: '006276', lastNo: '006325', range: '006276-006325', leafCount: 50, available, lowLeaves: available < 5 });
const leaf = (over: Record<string, unknown> = {}) => ({ id: LEAF, bookId: BOOK, bookRange: '006276-006325', bankLabel: account.label, chequeNo: '006276', status: 'AVAILABLE', version: 0, ...over });

afterEach(() => {
  session.setAccessToken(null);
  vi.unstubAllGlobals();
});

describe('cheque register (CHQ-01..05, 08)', () => {
  it('issues an unused cheque with BLANK dates and shows the low-leaves warning', async () => {
    let issued: Record<string, unknown> | null = null;
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: adminMe },
      'GET /api/v1/bank-accounts': { body: [account] },
      'GET /api/v1/cheque-books': { body: [book(3)] },
      'GET /api/v1/cheque-leaves': () => ({ body: { content: [issued ? leaf({ status: 'ISSUED', issuedTo: 'Shinde Finance', purpose: 'LOAN_PDC' }) : leaf()], totalElements: 1 } }),
      [`POST /api/v1/cheque-leaves/${LEAF}/issue`]: ({ body }) => {
        issued = body as Record<string, unknown>;
        return { body: leaf({ status: 'ISSUED', issuedTo: 'Shinde Finance' }) };
      },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', '/cheques');
    render(<App />);

    expect(await screen.findByText(/Cheque books running out/)).toBeInTheDocument();
    expect(screen.getByText(/only 3 unused cheques left/)).toBeInTheDocument();

    await user.click(await screen.findByRole('button', { name: 'Issue' }));
    const dialog = screen.getByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Issue cheque' }));
    expect(within(dialog).getByText('Required')).toBeInTheDocument();
    await user.type(within(dialog).getByLabelText(/Issued to/), 'Shinde Finance');
    await user.type(within(dialog).getByLabelText(/Amount/), '200000');
    await user.click(within(dialog).getByRole('button', { name: 'Issue cheque' }));

    expect(await screen.findByText('Shinde Finance')).toBeInTheDocument();
    expect(issued).toEqual({ purpose: 'LOAN_PDC', issuedTo: 'Shinde Finance', amount: 20_000_000, version: 0 });
  });

  it('shows the clear message when someone else issued the cheque first', async () => {
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: adminMe },
      'GET /api/v1/bank-accounts': { body: [account] },
      'GET /api/v1/cheque-books': { body: [book(40)] },
      'GET /api/v1/cheque-leaves': { body: { content: [leaf()], totalElements: 1 } },
      [`POST /api/v1/cheque-leaves/${LEAF}/issue`]: {
        status: 409,
        body: { code: 'CHEQUE_ALREADY_ISSUED', detail: 'Cheque 006276 is already issued or was changed by someone else. Reload and choose another cheque.' },
      },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', '/cheques');
    render(<App />);
    await user.click(await screen.findByRole('button', { name: 'Issue' }));
    const dialog = screen.getByRole('dialog');
    await user.type(within(dialog).getByLabelText(/Issued to/), 'Patil');
    await user.click(within(dialog).getByRole('button', { name: 'Issue cheque' }));
    expect(await within(dialog).findByText(/already issued/)).toBeInTheDocument();
    expect(screen.queryByText(/Cheque books running out/)).not.toBeInTheDocument();
  });

  it('adds a cheque book and tells how many cheques it has', async () => {
    let created: Record<string, unknown> | null = null;
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: adminMe },
      'GET /api/v1/bank-accounts': { body: [account] },
      'GET /api/v1/cheque-books': { body: [] },
      'POST /api/v1/cheque-books': ({ body }) => {
        created = body as Record<string, unknown>;
        return { status: 201, body: book(50) };
      },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', '/cheques?tab=books');
    render(<App />);
    await user.click(await screen.findByRole('button', { name: 'Add cheque book' }));
    const dialog = screen.getByRole('dialog');
    await user.type(within(dialog).getByLabelText(/First cheque no/), '006276');
    await user.type(within(dialog).getByLabelText(/Last cheque no/), '006325');
    expect(within(dialog).getByText(/This book has 50 cheques/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Add book' }));
    expect(await screen.findByText(/Cheque book 006276-006325 added with 50 cheques/)).toBeInTheDocument();
    expect(created).toEqual({ bankAccountId: ACC, firstNo: '006276', lastNo: '006325' });
  });
});
