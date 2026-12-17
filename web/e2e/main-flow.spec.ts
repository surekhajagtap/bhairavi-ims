import { expect, test } from '@playwright/test';

import { apiLogin, OWNER, post, put, uiLogin } from './helpers';

/**
 * TRD section 9 smoke test, on its own fresh database: staff add an investor and an investment and send it for
 * approval; the owner approves it (Ref. No. taken), marks the first payout paid and downloads the investment note.
 */
test('investor → investment → approval → payout paid → note PDF', async ({ browser }) => {
  // Setup through the API: a cheque book with one leaf, and a staff login.
  const owner = await apiLogin(OWNER.email, OWNER.password, OWNER.email);
  const account = await post('/api/v1/bank-accounts', { bank: 'Bank of Maharashtra', branch: 'Lohoner', accountNo: '60312255675', ifsc: 'MAHB0001234' }, owner);
  await post('/api/v1/cheque-books', { bankAccountId: account.id, firstNo: '009661', lastNo: '009662' }, owner);
  const staff = { mobile: '9700000002', email: 'e2e.staff@test.local', password: 'e2e-staff-pass-1' };
  const user = await post('/api/v1/users', { name: 'Asha Staff', role: 'EMPLOYEE', ...staff }, owner);
  // Investor and investment screens are off for new employees until the owner gives them (Users and rights).
  await put(`/api/v1/users/${String(user.id)}/permissions`, {
    permissions: [
      { code: 'INVESTOR:VIEW', scope: 'OWN' },
      { code: 'INVESTOR:CREATE' },
      { code: 'INVESTMENT:VIEW', scope: 'OWN' },
      { code: 'INVESTMENT:EDIT', scope: 'OWN' },
      { code: 'INVESTMENT:CREATE' },
      { code: 'NOTIFICATION:VIEW' },
    ],
  }, owner);

  // 1. Staff: new investor, new investment, send for approval.
  const staffPage = await (await browser.newContext()).newPage();
  await uiLogin(staffPage, staff.mobile, staff.password, staff.email);
  await staffPage.getByRole('link', { name: 'Investors' }).first().click();
  await staffPage.getByRole('button', { name: /New investor|Add the first investor/ }).first().click();
  await staffPage.getByLabel('Name in English *').fill('Ramesh Shankar Patil');
  await staffPage.getByLabel('Mobile *').fill('9822012345');
  await staffPage.getByRole('button', { name: 'Create' }).click();
  await expect(staffPage).toHaveURL(/\/investors\/[0-9a-f-]{36}$/);
  await staffPage.getByRole('button', { name: 'New investment' }).or(staffPage.getByRole('link', { name: 'New investment' })).first().click();

  await staffPage.getByLabel('Amount invested *').fill('1000000');
  await staffPage.getByLabel('Investment date *').fill('2026-10-06');
  await staffPage.getByLabel('Return rate *').fill('2');
  await staffPage.getByLabel('Payout day of month').fill('6');
  await staffPage.getByLabel('Security cheque *').click();
  await staffPage.getByRole('option', { name: /009661/ }).click();
  await expect(staffPage.getByLabel('Calculation').getByText(/₹20,000.00/).first()).toBeVisible();
  await staffPage.getByRole('button', { name: 'Save and send for approval' }).click();
  await expect(staffPage.getByText(/Waiting for an Admin to approve/)).toBeVisible();
  const investmentUrl = staffPage.url();

  // 2. Owner: approve, see payouts, mark the first one paid, download the note.
  const ownerPage = await (await browser.newContext({ acceptDownloads: true })).newPage();
  await uiLogin(ownerPage, OWNER.email, OWNER.password, OWNER.email);
  await ownerPage.goto(investmentUrl);
  await ownerPage.getByRole('button', { name: 'Approve and activate' }).click();
  await ownerPage.getByRole('dialog').getByRole('button', { name: 'Approve' }).click();
  await expect(ownerPage.getByRole('heading', { name: /^MOIN001\/\d{4}$/ })).toBeVisible();

  const schedule = ownerPage.getByRole('table').filter({ hasText: 'Return 1' });
  await expect(schedule.getByText('06/11/2026')).toBeVisible();
  await schedule.getByRole('button', { name: 'Mark paid' }).first().click();
  const dialog = ownerPage.getByRole('dialog');
  await dialog.getByLabel('UTR / transaction number').fill('T2611061234');
  await dialog.getByRole('button', { name: 'Mark paid' }).click();
  await expect(schedule.getByText(/^Paid/).first()).toBeVisible();

  const download = ownerPage.waitForEvent('download');
  await ownerPage.getByRole('button', { name: 'Download PDF' }).click();
  const file = await download;
  expect(file.suggestedFilename()).toMatch(/^Note-MOIN001-\d{4}\.pdf$/);
  const path = await file.path();
  const bytes = await (await import('node:fs/promises')).readFile(path!);
  expect(bytes.subarray(0, 5).toString()).toBe('%PDF-');
});
