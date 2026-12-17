import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { session } from '../../api/session';
import { App } from '../../app/App';
import { mockApi, ownerMe, tokens } from '../../test/mockApi';
import { parsePosition } from '../tasks/NewTaskDialog';
import { routeLink } from './RouteView';

// Leaflet needs a real browser; the map itself is checked by hand / e2e. Here: it is shown with the day's points.
vi.mock('./RouteMap', () => ({
  default: ({ points }: { points: unknown[] }) => <div aria-label="Route map">{points.length} points on map</div>,
}));

const me = {
  ...ownerMe,
  permissions: [...ownerMe.permissions, ...['ATTENDANCE:VIEW', 'LOCATION:VIEW'].map((code) => ({ code, scope: 'ALL' }))],
  menu: [...ownerMe.menu, { key: 'attendance', label: 'Attendance', requires: 'ATTENDANCE:VIEW' }],
};

afterEach(() => {
  session.setAccessToken(null);
  vi.unstubAllGlobals();
});

const route = {
  userId: 'a',
  name: 'Asha',
  date: '2027-01-11',
  consent: true,
  distanceKm: 96.4,
  points: [
    { at: '2027-01-11T03:00:00Z', lat: 20.548, lng: 74.228, accuracyM: 8, mocked: false, source: 'BACKGROUND' },
    { at: '2027-01-11T05:00:00Z', lat: 20.005, lng: 73.76, accuracyM: 12, mocked: false, source: 'BACKGROUND' },
  ],
  gaps: [{ from: '2027-01-11T03:00:00Z', to: '2027-01-11T05:00:00Z', minutes: 120 }],
  tasks: [{ taskId: 't', title: 'Bank work', place: 'Nashik, College Road', source: 'TASK_DONE', at: '2027-01-11T05:30:00Z', lat: 20.03, lng: 73.76, metresFromPlace: 2800, far: true }],
};

describe('route of the day (location tracking)', () => {
  it('Admin opens a route: summary, gap warning, outside work proof and map links', async () => {
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: me },
      'GET /api/v1/attendance/board': { body: { date: '2027-01-11', dayType: 'WORKING', rows: [{ userId: 'a', name: 'Asha', state: 'OUT_ON_DUTY', record: { id: '1', inAt: '2027-01-11T02:55:00Z', minutesLate: 0, flagged: false } }] } },
      'GET /api/v1/tracking/route': { body: route },
    });
    const user = userEvent.setup();
    window.history.pushState({}, '', '/attendance');
    render(<App />);
    await user.click(await screen.findByRole('button', { name: 'Route' }));
    const dialog = await screen.findByRole('dialog');
    expect(await within(dialog).findByText('About 96.4 km travelled')).toBeInTheDocument();
    expect(await within(dialog).findByLabelText('Route map')).toHaveTextContent('points on map');
    expect(within(dialog).getByText(/No location for 2 h 0 min \(8:30 am – 10:30 am\)/)).toBeInTheDocument();
    expect(within(dialog).getByText(/2.8 km from Nashik, College Road/)).toBeInTheDocument();
    expect(within(dialog).getByText('Far from the place')).toBeInTheDocument();
    expect(within(dialog).getByRole('link', { name: 'Open route in Google Maps' })).toHaveAttribute(
      'href',
      'https://www.google.com/maps/dir/20.548,74.228/20.005,73.76',
    );
  });

  it('reads a map position pasted from Google Maps', () => {
    expect(parsePosition('20.0050, 73.7600')).toEqual([20.005, 73.76]);
    expect(parsePosition(' 20.5,74.2 ')).toEqual([20.5, 74.2]);
    expect(parsePosition('Nashik')).toBeNull();
    expect(parsePosition('95, 73')).toBeNull();
    expect(routeLink({ points: [] } as never)).toBeNull();
  });
});
