import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { session } from '../../api/session';
import { App } from '../../app/App';
import { mockApi, ownerMe, tokens } from '../../test/mockApi';

const me = {
  ...ownerMe,
  permissions: [...ownerMe.permissions, { code: 'ATTENDANCE:VIEW', scope: 'ALL' }],
  menu: [...ownerMe.menu, { key: 'attendance', label: 'Attendance', requires: 'ATTENDANCE:VIEW' }],
};

afterEach(() => {
  session.setAccessToken(null);
  vi.unstubAllGlobals();
});

describe('attendance page (ATT-07)', () => {
  it('shows the day: in, late, absent, and check-ins that need a look', async () => {
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: me },
      'GET /api/v1/attendance/board': {
        body: {
          date: '2027-01-11',
          dayType: 'WORKING',
          rows: [
            { userId: 'a', name: 'Asha', state: 'LATE', record: { id: '1', inAt: '2027-01-11T02:55:00Z', minutesLate: 15, lateReason: 'Bus', flagged: false } },
            { userId: 'b', name: 'Ravi', state: 'IN_OFFICE', record: { id: '2', inAt: '2027-01-11T02:30:00Z', minutesLate: 0, flagged: true, flagReason: 'Weak GPS (±150 m)' } },
            { userId: 'c', name: 'Sunita', state: 'ABSENT' },
          ],
        },
      },
    });
    window.history.pushState({}, '', '/attendance');
    render(<App />);
    const table = await screen.findByRole('table', { name: 'Attendance of the day' });
    expect(within(table).getByText('Late 15 min')).toBeInTheDocument();
    expect(within(table).getByText('8:25 am')).toBeInTheDocument();
    expect(within(table).getByText('Absent')).toBeInTheDocument();
    expect(screen.getByText(/1 check-in needs a look/)).toBeInTheDocument();
    expect(screen.getByText(/Ravi – Weak GPS/)).toBeInTheDocument();
    expect(screen.getByText('Absent: 1')).toBeInTheDocument();
  });

  it('month report with each day and the Excel download', async () => {
    const calls = mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: me },
      'GET /api/v1/attendance/report': {
        body: [{ userId: 'a', name: 'Asha', role: 'EMPLOYEE', workingDays: 13, present: 11, late: 2, outOnDuty: 1, absent: 2, workedMin: 6300, flagged: 0 }],
      },
      'GET /api/v1/attendance': { body: [{ id: '1', workDate: '2026-12-14', status: 'LATE', minutesLate: 12, inAt: '2026-12-14T02:52:00Z', lateReason: 'Bus' }] },
      'GET /api/v1/attendance/report.xlsx': { body: 'xlsx' },
    });
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:x'), revokeObjectURL: vi.fn() }));
    const user = userEvent.setup();
    window.history.pushState({}, '', '/attendance?tab=month');
    render(<App />);
    const table = await screen.findByRole('table', { name: 'Month report' });
    expect(await within(table).findByText('105 h 0 min')).toBeInTheDocument();
    await user.click(within(table).getByText('Asha'));
    const dialog = await screen.findByRole('dialog');
    expect(await within(dialog).findByText('Late (12 min)')).toBeInTheDocument();
    expect(within(dialog).getByText('Bus')).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Close' }));
    await user.click(screen.getByRole('button', { name: 'Download Excel' }));
    await vi.waitFor(() => expect(calls.some((c) => c.path === '/api/v1/attendance/report.xlsx')).toBe(true));
  });
});
