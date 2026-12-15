import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { session } from '../../api/session';
import { App } from '../../app/App';
import { mockApi, tokens } from '../../test/mockApi';

const ME = '00000000-0000-7000-8000-000000000009';
const T1 = '00000000-0000-7000-8000-0000000000d1';
const me = {
  id: ME,
  name: 'Asha',
  role: 'EMPLOYEE',
  permissions: ['TASK:VIEW', 'TASK:EDIT', 'TASK:CREATE'].map((code) => ({ code, scope: 'OWN' })),
  menu: [
    { key: 'home', label: 'Home' },
    { key: 'tasks', label: 'To-dos', requires: 'TASK:VIEW' },
  ],
};
const task = (over: Record<string, unknown> = {}) => ({
  id: T1,
  title: 'Deposit cheques at SBI',
  assignee: { id: ME, name: 'Asha' },
  assigner: { id: 'x', name: 'Owner' },
  type: { id: 't', name: 'Bank work', defaultTatMin: 240, active: true },
  priority: 'HIGH',
  status: 'TODO',
  slaState: 'RED',
  dueAt: new Date(Date.now() - 3600_000).toISOString(),
  tatMin: 240,
  canWork: true,
  canCheck: false,
  ...over,
});

afterEach(() => {
  session.setAccessToken(null);
  vi.unstubAllGlobals();
});

function page(view: string, content: unknown[]) {
  return { content, totalElements: content.length, page: 0, size: 200, totalPages: 1, view };
}

describe('to-do board (TASK-01, 03, 06, 09)', () => {
  it('shows late work on Today in red and marks it done with a remark', async () => {
    const calls = mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: me },
      'GET /api/v1/tasks': ({ search }) => ({ body: page(search.get('view')!, search.get('view') === 'TODAY' || search.get('view') === 'LATE' ? [task()] : []) }),
      [`POST /api/v1/tasks/${T1}/done`]: { body: task({ status: 'DONE' }) },
      [`POST /api/v1/tasks/${T1}/cant-do`]: { body: task({ status: 'CANT_DO' }) },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', '/tasks');
    render(<App />);

    const card = await screen.findByLabelText('To-do Deposit cheques at SBI');
    expect(within(card).getByText('Late')).toBeInTheDocument();
    expect(within(card).getByText('Urgent')).toBeInTheDocument();
    expect(within(card).getByText(/From: Owner/)).toBeInTheDocument();

    // Can't do needs a reason.
    await user.click(within(card).getByRole('button', { name: "Can't do" }));
    const dialog = screen.getByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: "Can't do" }));
    expect(within(dialog).getByText('Please write the reason')).toBeInTheDocument();
    await user.click(within(dialog).getByRole('button', { name: 'Cancel' }));

    await user.click(within(card).getByRole('button', { name: 'Done' }));
    const done = screen.getByRole('dialog');
    await user.type(within(done).getByLabelText(/What did you do/), 'Deposited 3 cheques');
    await user.click(within(done).getByRole('button', { name: 'Done' }));
    await vi.waitFor(() => expect(calls.find((c) => c.path.endsWith('/done'))?.body).toEqual({ remark: 'Deposited 3 cheques' }));
  });

  it('gives a new to-do with the type usual time and a checklist', async () => {
    const calls = mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: me },
      'GET /api/v1/tasks': ({ search }) => ({ body: page(search.get('view')!, []) }),
      'GET /api/v1/tasks/people': { body: [{ id: ME, name: 'Asha' }] },
      'GET /api/v1/task-types': { body: [{ id: 'bank', name: 'Bank work', defaultTatMin: 240, active: true }] },
      'POST /api/v1/tasks': { status: 201, body: [task({ status: 'TODO', slaState: 'GREEN' })] },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', '/tasks');
    render(<App />);
    expect(await screen.findByText('Nothing to do today. Well done!')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'New to-do' }));
    const dialog = screen.getByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: 'Save' }));
    expect(within(dialog).getByText('Write what needs to be done')).toBeInTheDocument();

    await user.type(within(dialog).getByLabelText(/What needs to be done/), 'Deposit cheques');
    await user.click(within(dialog).getByLabelText('Type'));
    await user.click(await screen.findByRole('option', { name: /Bank work \(4 hours\)/ }));
    expect(within(dialog).getByLabelText(/^Hours/)).toHaveValue(4);
    await user.type(within(dialog).getByLabelText(/Checklist/), 'Fill slip{enter}Get stamp');
    await user.click(within(dialog).getByRole('button', { name: 'Save' }));
    await vi.waitFor(() =>
      expect(calls.find((c) => c.method === 'POST' && c.path === '/api/v1/tasks')?.body).toMatchObject({
        title: 'Deposit cheques',
        typeId: 'bank',
        assigneeIds: [ME],
        tatHours: 4,
        priority: 'NORMAL',
        checklist: ['Fill slip', 'Get stamp'],
      }),
    );
  });
});
