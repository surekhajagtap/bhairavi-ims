import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { session } from '../../api/session';
import { App } from '../../app/App';
import { mockApi, ownerMe, tokens } from '../../test/mockApi';

const me = {
  ...ownerMe,
  permissions: [...ownerMe.permissions, ...['SETTINGS:VIEW', 'SETTINGS:EDIT', 'IMPORT:RUN'].map((code) => ({ code, scope: 'ALL' }))],
};

afterEach(() => {
  session.setAccessToken(null);
  vi.unstubAllGlobals();
});

describe('import of existing records', () => {
  it('checks the file, lists problems per row, then imports after the file is correct', async () => {
    let bad = true;
    const calls = mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: me },
      'GET /api/v1/settings/office': { body: { officeLat: 20.5, officeLng: 74.2 } },
      'POST /api/v1/imports/check': () => ({
        body: bad
          ? { saved: false, investors: 1, investments: 0, chequeBooks: 0, problems: [{ sheet: 'Investments', row: 3, message: 'No investor with mobile 9822012345' }] }
          : { saved: false, investors: 2, investments: 2, chequeBooks: 1, problems: [] },
      }),
      'POST /api/v1/imports/run': { body: { saved: true, investors: 2, investments: 2, chequeBooks: 1, cheques: 50, payouts: 40, payoutsMarkedPaid: 30, problems: [] } },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', '/settings?tab=import');
    render(<App />);
    const input = (await screen.findByText('Choose Excel file')).closest('label')!.querySelector('input')!;
    await user.upload(input, new File(['x'], 'records.xlsx'));
    await user.click(screen.getByRole('button', { name: 'Check' }));
    const problems = await screen.findByRole('table', { name: 'Problems' });
    expect(within(problems).getByText('No investor with mobile 9822012345')).toBeInTheDocument();
    expect(screen.getByText(/1 problem found. Nothing was saved/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '3. Import' })).not.toBeInTheDocument();

    bad = false;
    await user.click(screen.getByRole('button', { name: 'Check' }));
    expect(await screen.findByText(/The file is correct: 2 investors, 2 investments, 1 cheque books/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: '3. Import' }));
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Import' }));
    expect(await screen.findByText(/Saved: 2 investors, 2 investments \(40 payouts, 30/)).toBeInTheDocument();
    expect(calls.filter((c) => c.path === '/api/v1/imports/run')).toHaveLength(1);
  });
});
