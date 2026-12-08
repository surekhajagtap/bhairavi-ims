import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { session } from '../../api/session';
import { App } from '../../app/App';
import { employeeMe, mockApi, ownerMe, tokens } from '../../test/mockApi';

const ID = '00000000-0000-7000-8000-0000000000b1';
const OTHER = '00000000-0000-7000-8000-0000000000b2';

const adminMe = {
  ...ownerMe,
  permissions: [
    { code: 'INVESTOR:VIEW', scope: 'ALL' },
    { code: 'INVESTOR:CREATE', scope: 'ALL' },
    { code: 'INVESTOR:EDIT', scope: 'ALL' },
    { code: 'FILE:UPLOAD', scope: 'ALL' },
    { code: 'FILE:VIEW', scope: 'ALL' },
    { code: 'PII:VIEW', scope: 'ALL' },
  ],
  menu: [
    { key: 'home', label: 'Home' },
    { key: 'investors', label: 'Investors', requires: 'INVESTOR:VIEW' },
  ],
};

const investor = (over: Record<string, unknown> = {}) => ({
  id: ID,
  customerNo: 'C0001',
  nameEn: 'Ramesh Patil',
  nameMr: 'रमेश पाटील',
  mobile: '9876543210',
  aadhaar: '234523458020',
  pan: 'ABCDE1234F',
  bankAccount: '00123456789',
  ifsc: 'SBIN0001234',
  nominees: [{ name: 'Sunita Patil', relation: 'Wife', mobile: '9876500001', sharePercent: 100 }],
  piiVisible: true,
  createdAt: '2026-12-07T04:00:00Z',
  ...over,
});

afterEach(() => {
  session.setAccessToken(null);
  vi.unstubAllGlobals();
});

describe('investor screens (INVR-01, 02, 03, 05)', () => {
  it('creates an investor with a nominee and warns about a duplicate mobile before saving', async () => {
    let posted: Record<string, unknown> | null = null;
    const calls = mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: adminMe },
      'GET /api/v1/investors': { body: { content: [], page: 0, size: 25, totalElements: 0, totalPages: 0 } },
      'GET /api/v1/investors/duplicates': ({ search }) => ({
        body: search.get('mobile') === '9876543210' ? [{ id: OTHER, customerNo: 'C0007', nameEn: 'R. Patil', matchedOn: ['MOBILE'] }] : [],
      }),
      'POST /api/v1/investors': ({ body }) => {
        posted = body as Record<string, unknown>;
        return { status: 201, body: { investor: investor(), duplicates: [{ id: OTHER, customerNo: 'C0007', nameEn: 'R. Patil', matchedOn: ['MOBILE'] }] } };
      },
      [`GET /api/v1/investors/${ID}`]: { body: investor() },
      [`GET /api/v1/investors/${ID}/documents`]: { body: [] },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', '/investors');
    render(<App />);

    await user.click(await screen.findByRole('button', { name: 'New investor' }));
    const dialog = screen.getByRole('dialog');
    await user.type(within(dialog).getByLabelText(/Name in English/), 'Ramesh Patil');
    await user.type(within(dialog).getByLabelText(/^Mobile/), '9876543210');
    await user.tab();
    expect(await within(dialog).findByText(/Is this the same person/)).toBeInTheDocument();
    expect(within(dialog).getByText(/C0007 · R. Patil/)).toBeInTheDocument();

    await user.type(within(dialog).getByLabelText(/Aadhaar number/), '2345 2345 8020');
    await user.type(within(dialog).getByLabelText(/^PAN/), 'abcde1234f');
    await user.click(within(dialog).getByRole('button', { name: 'Add nominee' }));
    await user.type(within(dialog).getByLabelText(/Nominee name/), 'Sunita Patil');
    await user.type(within(dialog).getByLabelText(/Relation/), 'Wife');
    await user.click(within(dialog).getByRole('button', { name: 'Create' }));

    expect(await screen.findByRole('heading', { name: 'Ramesh Patil' })).toBeInTheDocument();
    expect(posted).toMatchObject({
      nameEn: 'Ramesh Patil',
      mobile: '9876543210',
      aadhaar: '2345 2345 8020',
      pan: 'ABCDE1234F',
      nominees: [{ name: 'Sunita Patil', relation: 'Wife', sharePercent: 100 }],
    });
    expect(posted).not.toHaveProperty('bankAccount');
    expect(screen.getByText(/Possible duplicate of C0007/)).toBeInTheDocument();
    expect(calls.filter((c) => c.path === '/api/v1/investors' && c.method === 'POST')).toHaveLength(1);
  });

  it('checks nominee shares before sending', async () => {
    const calls = mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: adminMe },
      'GET /api/v1/investors': { body: { content: [], page: 0, size: 25, totalElements: 0, totalPages: 0 } },
      'GET /api/v1/investors/duplicates': { body: [] },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', '/investors');
    render(<App />);
    await user.click(await screen.findByRole('button', { name: 'New investor' }));
    const dialog = screen.getByRole('dialog');
    await user.type(within(dialog).getByLabelText(/Name in English/), 'Ramesh');
    await user.type(within(dialog).getByLabelText(/^Mobile/), '9876543210');
    await user.type(within(dialog).getByLabelText(/^PAN/), 'BAD');
    await user.click(within(dialog).getByRole('button', { name: 'Add nominee' }));
    await user.type(within(dialog).getByLabelText(/Nominee name/), 'A');
    await user.type(within(dialog).getByLabelText(/Relation/), 'Son');
    const share = within(dialog).getByLabelText('Share %');
    await user.clear(share);
    await user.type(share, '60');
    await user.click(within(dialog).getByRole('button', { name: 'Create' }));
    expect(await within(dialog).findByText('Nominee shares must add up to 100 %')).toBeInTheDocument();
    expect(within(dialog).getByText('PAN must look like ABCDE1234F')).toBeInTheDocument();
    expect(calls.some((c) => c.method === 'POST' && c.path === '/api/v1/investors')).toBe(false);
  });

  it('shows masked numbers to a user without PII rights and hides Edit without the edit right', async () => {
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: employeeMe }, // INVESTOR:VIEW only
      [`GET /api/v1/investors/${ID}`]: {
        body: investor({ aadhaar: 'XXXX XXXX 8020', pan: 'XXXXXX234F', bankAccount: 'XXXXXXX6789', piiVisible: false }),
      },
      [`GET /api/v1/investors/${ID}/documents`]: {
        body: [{ id: OTHER, fileName: 'pan.pdf', docType: 'PAN', docVersion: 2, createdAt: '2026-12-07T04:00:00Z' }],
      },
    });
    window.history.pushState({}, '', `/investors/${ID}`);
    render(<App />);
    expect(await screen.findByText('XXXX XXXX 8020')).toBeInTheDocument();
    expect(screen.getByText('Masked')).toBeInTheDocument();
    expect(await screen.findByText('v2')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Edit' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Upload/ })).not.toBeInTheDocument();
  });

  it('deletes a document after confirming', async () => {
    let docs = [
      { id: OTHER, fileName: 'pan-new.pdf', docType: 'PAN', docVersion: 2, createdAt: '2026-12-07T05:00:00Z' },
      { id: ID, fileName: 'pan-old.pdf', docType: 'PAN', docVersion: 1, createdAt: '2026-12-07T04:00:00Z' },
    ];
    const calls = mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: adminMe },
      [`GET /api/v1/investors/${ID}`]: { body: investor() },
      [`GET /api/v1/investors/${ID}/documents`]: () => ({ body: docs }),
      [`DELETE /api/v1/investors/${ID}/documents/${OTHER}`]: () => {
        docs = docs.filter((d) => d.id !== OTHER);
        return { status: 204 };
      },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', `/investors/${ID}`);
    render(<App />);
    await user.click(await screen.findByRole('button', { name: 'Delete PAN card v2' }));
    const dialog = screen.getByRole('dialog');
    expect(within(dialog).getByText(/pan-new.pdf/)).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Delete' }));
    await vi.waitFor(() => expect(screen.queryByText('pan-new.pdf')).not.toBeInTheDocument());
    expect(screen.getByText('pan-old.pdf')).toBeInTheDocument();
    expect(calls.some((c) => c.method === 'DELETE')).toBe(true);
  });

  it('lists investors and searches', async () => {
    const calls = mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: adminMe },
      'GET /api/v1/investors': ({ search }) => ({
        body: {
          content: search.get('q') === 'C0001' || !search.get('q') ? [{ id: ID, customerNo: 'C0001', nameEn: 'Ramesh Patil', mobile: '9876543210', pan: 'XXXXXX234F' }] : [],
          page: 0,
          size: 25,
          totalElements: 1,
          totalPages: 1,
        },
      }),
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', '/investors');
    render(<App />);
    expect(await screen.findByText('Ramesh Patil')).toBeInTheDocument();
    await user.type(screen.getByPlaceholderText('Search name, customer no. or mobile'), 'C0001');
    await vi.waitFor(() => expect(calls.some((c) => c.path === '/api/v1/investors' && c.method === 'GET')).toBe(true));
    await vi.waitFor(() =>
      expect(calls.filter((c) => c.path === '/api/v1/investors').length).toBeGreaterThanOrEqual(2),
    );
  });
});
