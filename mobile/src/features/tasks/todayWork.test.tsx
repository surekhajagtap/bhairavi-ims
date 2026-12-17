import { fireEvent, render, screen, waitFor } from '@testing-library/react-native';

import { session as memorySession } from '../../api/session';
import { Providers } from '../../providers/Providers';
import { mockApi } from '../../test/mockApi';
import { dueText, TodayWork } from './TodayWork';

const T1 = '00000000-0000-7000-8000-0000000000d1';
const task = {
  id: T1,
  title: 'Deposit cheques at SBI',
  assigner: { id: 'x', name: 'Owner' },
  status: 'TODO',
  slaState: 'RED',
  dueAt: '2027-01-04T05:00:00Z',
};

afterEach(() => memorySession.setAccessToken(null));

describe("today's work on the phone", () => {
  it('lists late work in red and needs a reason for "Can\'t do"', async () => {
    memorySession.setAccessToken('access-1');
    const calls = mockApi({
      'GET /api/v1/tasks': { body: { content: [task], totalElements: 1 } },
      [`POST /api/v1/tasks/${T1}/start`]: { body: { ...task, status: 'IN_PROGRESS' } },
      [`POST /api/v1/tasks/${T1}/cant-do`]: { body: { ...task, status: 'CANT_DO' } },
    });
    await render(
      <Providers>
        <TodayWork />
      </Providers>,
    );
    expect(await screen.findByText('Deposit cheques at SBI')).toBeOnTheScreen();
    expect(screen.getByText(/^Late · Finish by/)).toBeOnTheScreen();
    expect(screen.getByText('From Owner')).toBeOnTheScreen();

    await fireEvent.press(screen.getByRole('button', { name: 'Start Deposit cheques at SBI' }));
    await waitFor(() => expect(calls.some((c) => c.path.endsWith('/start'))).toBe(true));

    await fireEvent.press(screen.getByRole('button', { name: "Can't do Deposit cheques at SBI" }));
    await fireEvent.press(screen.getByRole('button', { name: 'Send reason' }));
    expect(await screen.findByText('Please write the reason')).toBeOnTheScreen();
    await fireEvent.changeText(screen.getByLabelText("Why can't you do it?"), 'Bank closed');
    await fireEvent.press(screen.getByRole('button', { name: 'Send reason' }));
    await waitFor(() => expect(calls.find((c) => c.path.endsWith('/cant-do'))?.body).toEqual({ reason: 'Bank closed' }));
  });

  it('Done is one tap; outside-office work also sends where the phone was', async () => {
    memorySession.setAccessToken('access-1');
    const outside = { ...task, outsideOffice: true };
    const calls = mockApi({
      'GET /api/v1/tasks': { body: { content: [outside], totalElements: 1 } },
      [`POST /api/v1/tasks/${T1}/done`]: { body: { ...outside, status: 'DONE' } },
      'POST /api/v1/tracking/points': { body: { saved: 1, skipped: 0 } },
    });
    await render(
      <Providers>
        <TodayWork />
      </Providers>,
    );
    await fireEvent.press(await screen.findByRole('button', { name: 'Done Deposit cheques at SBI' }));
    await waitFor(() => expect(calls.some((c) => c.path.endsWith('/done'))).toBe(true));
    await waitFor(() =>
      expect(calls.find((c) => c.path === '/api/v1/tracking/points')?.body).toMatchObject({
        points: [{ lat: 20.548, lng: 74.228, source: 'TASK_DONE', taskId: T1 }],
      }),
    );
  });

  it('shows due times in India time', () => {
    const now = new Date('2027-01-04T06:00:00Z'); // 11:30 am IST
    expect(dueText('2027-01-04T05:00:00Z', now)).toBe('Today 10:30 am');
    expect(dueText('2027-01-03T13:30:00Z', now)).toBe('Yesterday 7:00 pm');
    expect(dueText('2027-01-09T05:00:00Z', now)).toBe('Sat 9 Jan 10:30 am');
  });
});
