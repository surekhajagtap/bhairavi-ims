import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { session } from '../../api/session';
import { App } from '../../app/App';
import { mockApi, ownerMe, tokens } from '../../test/mockApi';

const NEW = '00000000-0000-7000-8000-0000000000e1';
const menu = [
  { key: 'home', label: 'Home' },
  { key: 'employees', label: 'Employees', requires: 'EMPLOYEE:VIEW' },
];
const owner = {
  ...ownerMe,
  permissions: ['EMPLOYEE:VIEW', 'EMPLOYEE:CREATE', 'EMPLOYEE:EDIT', 'EMPLOYEE:SALARY_VIEW'].map((code) => ({ code, scope: 'ALL' })),
  menu,
};
const asha = { id: NEW, name: 'Asha Patil', role: 'EMPLOYEE', mobile: '9800000002', email: 'asha@test.local', active: true, joiningDate: '2026-12-01', salary: 2_500_000, salaryVisible: true };

afterEach(() => {
  session.setAccessToken(null);
  vi.unstubAllGlobals();
});

describe('employees (EMP-01, 02, 03)', () => {
  it('creates an employee with login and monthly salary and lists the total', async () => {
    let created: Record<string, unknown> | null = null;
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: owner },
      'GET /api/v1/employees': () => ({ body: created ? [asha] : [] }),
      'POST /api/v1/employees': ({ body }) => {
        created = body as Record<string, unknown>;
        return { status: 201, body: asha };
      },
      [`GET /api/v1/employees/${NEW}`]: { body: asha },
      [`GET /api/v1/employees/${NEW}/documents`]: { body: [] },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', '/employees');
    render(<App />);
    await user.click(await screen.findByRole('button', { name: 'New employee' }));
    const dialog = screen.getByRole('dialog');
    await user.type(within(dialog).getByLabelText(/^Name/), 'Asha Patil');
    await user.type(within(dialog).getByLabelText(/^Mobile/), '9800000002');
    await user.type(within(dialog).getByLabelText(/^Email/), 'asha@test.local');
    await user.type(within(dialog).getByLabelText(/Monthly salary/), '25000');
    expect(within(dialog).getByText('₹25,000.00 per month')).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Create employee' }));
    expect(within(dialog).getByText('At least 8 characters')).toBeInTheDocument();
    await user.type(within(dialog).getByLabelText(/First password/), 'asha-secret-1');
    await user.click(within(dialog).getByRole('button', { name: 'Create employee' }));

    expect(await screen.findByRole('heading', { name: 'Asha Patil' })).toBeInTheDocument();
    expect(created).toMatchObject({ name: 'Asha Patil', mobile: '9800000002', role: 'EMPLOYEE', salary: 2_500_000, password: 'asha-secret-1' });
    expect(screen.getByText('₹25,000.00')).toBeInTheDocument();
  });

  it('shows my own details and salary on Home', async () => {
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: { id: NEW, name: 'Asha Patil', role: 'EMPLOYEE', permissions: [], menu: [{ key: 'home', label: 'Home' }] } },
      'GET /api/v1/me/employee': { body: asha },
    });
    window.history.pushState({}, '', '/');
    render(<App />);
    expect(await screen.findByText('My details')).toBeInTheDocument();
    expect(screen.getByText('₹25,000.00')).toBeInTheDocument();
    expect(screen.getByText('01/12/2026')).toBeInTheDocument();
  });
});
