import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { session } from '../../api/session';
import { App } from '../../app/App';
import { mockApi, ownerMe, tokens } from '../../test/mockApi';
import { emptyForm, toTerms } from './form';

const INVESTOR = '00000000-0000-7000-8000-0000000000c1';
const INV = '00000000-0000-7000-8000-0000000000c2';
const CHEQUE = '00000000-0000-7000-8000-0000000000c3';

const menu = [
  { key: 'home', label: 'Home' },
  { key: 'investments', label: 'Investments', requires: 'INVESTMENT:VIEW' },
];
const staffMe = {
  id: '00000000-0000-7000-8000-000000000009',
  name: 'Asha',
  role: 'EMPLOYEE',
  permissions: ['INVESTOR:VIEW', 'INVESTMENT:VIEW', 'INVESTMENT:CREATE', 'INVESTMENT:EDIT'].map((code) => ({ code, scope: 'OWN' })),
  menu,
};
const adminMe = {
  ...ownerMe,
  role: 'ADMIN',
  permissions: ['INVESTMENT:VIEW', 'INVESTMENT:CREATE', 'INVESTMENT:EDIT', 'INVESTMENT:ACTIVATE', 'INVESTMENT:OVERRIDE_RETURN'].map((code) => ({
    code,
    scope: 'ALL',
  })),
  menu,
};

const preview = {
  calculatedPayout: 2_000_000,
  payoutPerPeriod: 2_000_000,
  payoutDay: 6,
  firstPayoutDate: '2025-09-06',
  maturityAmount: 100_000_000,
  amountInWords: { en: 'Ten Lakh Rupees Only', mr: 'दहा लाख रुपये मात्र' },
  payoutInWords: { en: 'Twenty Thousand Rupees Only', mr: 'वीस हजार रुपये मात्र' },
  schedule: [
    { seq: 1, dueDate: '2025-09-06', amount: 2_000_000, kind: 'RETURN' },
    { seq: 2, dueDate: '2025-10-06', amount: 2_000_000, kind: 'RETURN' },
  ],
};

const investment = (over: Record<string, unknown> = {}) => ({
  id: INV,
  investor: { id: INVESTOR, customerNo: 'C0001', nameEn: 'Ramesh Patil', nameMr: 'रमेश पाटील' },
  status: 'DRAFT',
  type: 'MONTHLY',
  investDate: '2025-08-27',
  amount: 100_000_000,
  mode: 'NEFT',
  rateBp: 200,
  rateBasis: 'PER_MONTH',
  frequency: 'MONTHLY',
  payoutDay: 6,
  firstPayoutDate: '2025-09-06',
  payoutMode: 'UPI',
  payoutAmount: 2_000_000,
  payoutAmountCalculated: 2_000_000,
  tenureType: 'OPEN',
  noticeDays: 30,
  createdBy: staffMe.id,
  calculation: preview,
  ...over,
});

afterEach(() => {
  session.setAccessToken(null);
  vi.unstubAllGlobals();
});

describe('investment screens (INVT-01..04, approval)', () => {
  it('staff fill in the sample note, see the live calculation and send it for approval', async () => {
    let created: Record<string, unknown> | null = null;
    const calls = mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: staffMe },
      [`GET /api/v1/investors/${INVESTOR}`]: { body: { id: INVESTOR, customerNo: 'C0001', nameEn: 'Ramesh Patil', mobile: '9876543210' } },
      'GET /api/v1/investors': { body: { content: [{ id: INVESTOR, customerNo: 'C0001', nameEn: 'Ramesh Patil', mobile: '9876543210' }], totalElements: 1 } },
      'POST /api/v1/investments/preview': { body: preview },
      'GET /api/v1/cheque-leaves/available': { body: [{ id: CHEQUE, chequeNo: '006276', bankLabel: 'SBI · XXXXXXX1234' }] },
      'POST /api/v1/investments': ({ body }) => {
        created = body as Record<string, unknown>;
        return { status: 201, body: investment() };
      },
      [`POST /api/v1/investments/${INV}/submit`]: { body: investment({ status: 'PENDING_APPROVAL', submittedAt: '2026-12-07T05:00:00Z' }) },
      [`GET /api/v1/investments/${INV}`]: { body: investment({ status: 'PENDING_APPROVAL', submittedAt: '2026-12-07T05:00:00Z' }) },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', `/investments/new?investorId=${INVESTOR}`);
    render(<App />);

    await user.type(await screen.findByLabelText(/Amount invested/), '1000000');
    const date = screen.getByLabelText(/Investment date/);
    await user.clear(date);
    await user.type(date, '2025-08-27');
    await user.type(screen.getByLabelText(/^Return rate \*/), '2');
    await user.type(screen.getByLabelText(/Payout day of month/), '6');

    const card = screen.getByLabelText('Calculation');
    expect((await within(card).findAllByText(/₹20,000.00/)).length).toBeGreaterThan(0);
    expect(within(card).getByText('दहा लाख रुपये मात्र')).toBeInTheDocument();
    expect(screen.getByLabelText('First payout date')).toHaveValue('2025-09-06');

    // One plain question for the tenure, with the default one-month notice and a sentence that explains it.
    expect(screen.getAllByText(/until the investor asks for the money back, with 30 days \(1 month\) notice/).length).toBeGreaterThan(0);
    await user.click(screen.getByRole('radio', { name: /Fixed period/ }));
    await user.type(screen.getByLabelText(/Number of months/), '36');
    expect(screen.getAllByText(/Returns every month for 36 months; ₹10,00,000.00 principal returned/).length).toBeGreaterThan(0);
    await user.click(screen.getByRole('radio', { name: /No fixed end/ }));

    // The security cheque is compulsory before approval (owner, 8 Dec 2026).
    await user.click(screen.getByRole('button', { name: 'Save and send for approval' }));
    expect(await screen.findByText(/Choose the security cheque/)).toBeInTheDocument();
    expect(created).toBeNull();
    await user.click(screen.getByLabelText(/Security cheque/));
    await user.click(await screen.findByRole('option', { name: /Cheque 006276/ }));

    await user.click(screen.getByRole('button', { name: 'Save and send for approval' }));
    expect(await screen.findByText(/Waiting for an Admin to approve/)).toBeInTheDocument();
    expect(created).toMatchObject({
      investorId: INVESTOR,
      mode: 'NEFT',
      securityChequeId: CHEQUE,
      terms: { type: 'MONTHLY', amount: 100_000_000, rateBp: 200, rateBasis: 'PER_MONTH', payoutDay: 6, investDate: '2025-08-27' },
    });
    expect(created!.terms).not.toHaveProperty('firstPayoutDate'); // automatic date is left to the server
    expect(calls.some((c) => c.path === `/api/v1/investments/${INV}/submit`)).toBe(true);
    expect(screen.queryByRole('button', { name: /Activate/ })).not.toBeInTheDocument();
  });

  it('an Admin approves a waiting investment after confirming', async () => {
    let status = 'PENDING_APPROVAL';
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: adminMe },
      [`GET /api/v1/investments/${INV}`]: () => ({ body: investment({ status }) }),
      [`POST /api/v1/investments/${INV}/activate`]: () => {
        status = 'ACTIVE';
        return { body: investment({ status, refNo: 'MOIN001/2026' }) };
      },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', `/investments/${INV}`);
    render(<App />);
    expect(await screen.findByText(/waiting for your approval/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Approve and activate' }));
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Approve' }));
    expect(await screen.findByRole('heading', { name: 'MOIN001/2026' })).toBeInTheDocument();
  });

  it('an active investment has its note: print, download or share, with English or Marathi digits', async () => {
    const asked: string[] = [];
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: adminMe },
      [`GET /api/v1/investments/${INV}`]: { body: investment({ status: 'ACTIVE', refNo: 'MOIN001/2026' }) },
      [`GET /api/v1/investments/${INV}/note.pdf`]: ({ search }) => {
        asked.push(search.toString());
        return { body: '%PDF-1.7' };
      },
      [`GET /api/v1/investments/${INV}/notes`]: { body: [{ fileId: 'f1', digits: 'ENGLISH', version: 1, createdAt: '2026-12-14T05:00:00Z', sha256: 'ab' }] },
      [`POST /api/v1/investments/${INV}/notes/remake`]: ({ body }) => {
        asked.push(`remake:${(body as { reason: string }).reason}`);
        return { body: [] };
      },
    });
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:note'), revokeObjectURL: vi.fn() }));
    const user = userEvent.setup();
    window.history.pushState({}, '', `/investments/${INV}`);
    render(<App />);
    const panel = await screen.findByLabelText('Investment note');
    await user.click(within(panel).getByRole('button', { name: '१२३' }));
    await user.click(within(panel).getByRole('button', { name: 'Download PDF' }));
    await vi.waitFor(() => expect(asked).toEqual(['digits=MARATHI&download=true']));
    expect(await screen.findByText('Note downloaded.')).toBeInTheDocument();
    await user.click(within(panel).getByRole('button', { name: '123' }));
    expect(within(panel).getByText(/Saved copy from 14\/12\/2026.*It does not change later/)).toBeInTheDocument();

    // Correction after approval needs a reason; the old copy is kept.
    await user.click(within(panel).getByRole('button', { name: 'Make a corrected note' }));
    const dialog = screen.getByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Make corrected note' }));
    expect(within(dialog).getByText('Please write the reason')).toBeInTheDocument();
    await user.type(within(dialog).getByLabelText(/What was corrected/), 'Address corrected');
    await user.click(within(dialog).getByRole('button', { name: 'Make corrected note' }));
    await vi.waitFor(() => expect(asked).toContain('remake:Address corrected'));
  });

  it('sending back needs a reason', async () => {
    const calls = mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: adminMe },
      [`GET /api/v1/investments/${INV}`]: { body: investment({ status: 'PENDING_APPROVAL' }) },
      [`POST /api/v1/investments/${INV}/reject`]: { body: investment({ status: 'DRAFT', rejectionReason: 'Rate should be 1.5 %' }) },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', `/investments/${INV}`);
    render(<App />);
    await user.click(await screen.findByRole('button', { name: 'Send back' }));
    const dialog = screen.getByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Send back' }));
    expect(within(dialog).getByText('Please write the reason')).toBeInTheDocument();
    await user.type(within(dialog).getByLabelText('What should be corrected?'), 'Rate should be 1.5 %');
    await user.click(within(dialog).getByRole('button', { name: 'Send back' }));
    await vi.waitFor(() => expect(calls.find((c) => c.path.endsWith('/reject'))?.body).toEqual({ reason: 'Rate should be 1.5 %' }));
  });
});

describe('investment form values', () => {
  it('turns rupees and percent into paise and basis points', () => {
    const t = toTerms({ ...emptyForm('x'), amount: '10,00,000', rate: '1.5', investDate: '2025-08-27', payoutDay: '' });
    expect(t).toMatchObject({ type: 'MONTHLY', amount: 100_000_000, rateBp: 150, payoutDay: undefined, firstPayoutDate: undefined });
  });

  it('waits for the minimum before calculating', () => {
    expect(toTerms({ ...emptyForm('x'), amount: '', rate: '2' })).toBeNull();
    expect(toTerms({ ...emptyForm('x'), amount: '100000', rate: '' })).toBeNull();
    expect(toTerms({ ...emptyForm('x'), type: 'FIXED', amount: '500000', tenureMonths: '42' })).toBeNull();
    expect(toTerms({ ...emptyForm('x'), type: 'FIXED', amount: '500000', tenureMonths: '42', maturityAmount: '1000000' })).toMatchObject({
      type: 'FIXED',
      tenureMonths: 42,
      maturityAmount: 100_000_000,
    });
  });
});
