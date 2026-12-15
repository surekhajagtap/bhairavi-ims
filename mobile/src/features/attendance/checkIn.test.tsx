import { fireEvent, render, screen, waitFor } from '@testing-library/react-native';

import { session as memorySession } from '../../api/session';
import { Providers } from '../../providers/Providers';
import { mockApi } from '../../test/mockApi';
import { CheckInCard, timeText, workedText } from './CheckInCard';

type Loc = { permission: string; enabled: boolean; position: unknown };
const loc = () => (globalThis as unknown as { __mockLocation: Loc }).__mockLocation;

const today = (over: Record<string, unknown> = {}) => ({ date: '2027-01-04', officeSet: true, required: true, workingDay: true, radiusM: 100, ...over });
const record = (over: Record<string, unknown> = {}) => ({ id: 'a1', status: 'PRESENT', inAt: '2027-01-04T02:35:00Z', minutesLate: 0, flagged: false, ...over });

beforeEach(() => {
  memorySession.setAccessToken('access-1');
  Object.assign(loc(), { permission: 'granted', enabled: true, position: { coords: { latitude: 20.548, longitude: 74.228, accuracy: 8 }, mocked: false } });
});
afterEach(() => memorySession.setAccessToken(null));

async function show() {
  await render(
    <Providers>
      <CheckInCard />
    </Providers>,
  );
}

describe('check in on the phone (ATT-02..05)', () => {
  it('checks in with the GPS position and shows the time', async () => {
    let checkedIn = false;
    const calls = mockApi({
      'GET /api/v1/attendance/today': () => ({ body: today({ record: checkedIn ? record() : null }) }),
      'GET /api/v1/tasks': { body: { content: [] } },
      'POST /api/v1/attendance/check-in': () => {
        checkedIn = true;
        return { status: 201, body: record() };
      },
    });
    await show();
    await fireEvent.press(await screen.findByRole('button', { name: 'Check in' }));
    expect(await screen.findByText('Checked in at 8:05 am · On time')).toBeOnTheScreen();
    expect(calls.find((c) => c.path.endsWith('/check-in'))?.body).toEqual({ lat: 20.548, lng: 74.228, accuracyM: 8, mocked: false });
    expect(screen.getByRole('button', { name: 'Check out' })).toBeOnTheScreen();
  });

  it('asks for the reason when late, then checks in with it', async () => {
    const calls = mockApi({
      'GET /api/v1/attendance/today': { body: today({ record: null }) },
      'GET /api/v1/tasks': { body: { content: [] } },
      'POST /api/v1/attendance/check-in': ({ body }) =>
        (body as { lateReason?: string }).lateReason
          ? { status: 201, body: record({ status: 'LATE', minutesLate: 12 }) }
          : { status: 400, body: { code: 'LATE_REASON_REQUIRED', status: 400, detail: 'You are 12 minutes late. Please write the reason.' } },
    });
    await show();
    await fireEvent.press(await screen.findByRole('button', { name: 'Check in' }));
    expect(await screen.findByText('You are 12 minutes late. Please write the reason.')).toBeOnTheScreen();
    await fireEvent.press(screen.getByRole('button', { name: 'Send and check in' }));
    expect(await screen.findByText('Please write the reason')).toBeOnTheScreen();
    await fireEvent.changeText(screen.getByLabelText('Why are you late?'), 'Bus was late');
    await fireEvent.press(screen.getByRole('button', { name: 'Send and check in' }));
    await waitFor(() => expect(calls.filter((c) => c.path.endsWith('/check-in')).at(-1)?.body).toMatchObject({ lateReason: 'Bus was late' }));
  });

  it('explains when the person is too far from the office', async () => {
    mockApi({
      'GET /api/v1/attendance/today': { body: today({ record: null }) },
      'GET /api/v1/tasks': { body: { content: [] } },
      'POST /api/v1/attendance/check-in': {
        status: 400,
        body: { code: 'OUTSIDE_OFFICE', status: 400, detail: 'You are 300 m from the office. Please come within 100 m of the office, or ask for an outside-office to-do.' },
      },
    });
    await show();
    await fireEvent.press(await screen.findByRole('button', { name: 'Check in' }));
    expect(await screen.findByText(/You are 300 m from the office/)).toBeOnTheScreen();
  });

  it('says how to allow location when it is blocked', async () => {
    loc().permission = 'denied';
    const calls = mockApi({ 'GET /api/v1/attendance/today': { body: today({ record: null }) }, 'GET /api/v1/tasks': { body: { content: [] } } });
    await show();
    await fireEvent.press(await screen.findByRole('button', { name: 'Check in' }));
    expect(await screen.findByText(/The app needs your location to check in/)).toBeOnTheScreen();
    expect(calls.some((c) => c.path.endsWith('/check-in'))).toBe(false);
  });

  it('shows out on duty with the to-do, then the hours after check-out', async () => {
    mockApi({
      'GET /api/v1/attendance/today': {
        body: today({ record: record({ status: 'OUT_ON_DUTY', taskId: 't1', outAt: '2027-01-04T13:20:00Z', workedMin: 645 }) }),
      },
      'GET /api/v1/tasks': { body: { content: [{ id: 't1', title: 'Visit investor at Deola' }] } },
    });
    await show();
    expect(await screen.findByText('Checked in at 8:05 am · Out on duty')).toBeOnTheScreen();
    expect(await screen.findByText('For: Visit investor at Deola')).toBeOnTheScreen();
    expect(screen.getByText('Checked out at 6:50 pm · Worked 10 h 45 min')).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: 'Check out' })).toBeNull();
  });

  it('waits for the office location', async () => {
    mockApi({ 'GET /api/v1/attendance/today': { body: today({ officeSet: false, record: null }) }, 'GET /api/v1/tasks': { body: { content: [] } } });
    await show();
    expect(await screen.findByText(/office location is not set yet/)).toBeOnTheScreen();
    expect(screen.queryByRole('button', { name: 'Check in' })).toBeNull();
  });

  it('formats India times and hours', () => {
    expect(timeText('2027-01-04T13:20:00Z')).toBe('6:50 pm');
    expect(workedText(645)).toBe('10 h 45 min');
    expect(workedText(40)).toBe('40 min');
  });
});
