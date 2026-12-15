import { render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { session } from '../../api/session';
import { App } from '../../app/App';
import { mockApi, ownerMe, tokens } from '../../test/mockApi';

afterEach(() => {
  session.setAccessToken(null);
  vi.unstubAllGlobals();
});

const owner = { ...ownerMe, permissions: [...ownerMe.permissions, { code: 'SETTINGS:EDIT', scope: 'ALL' }, { code: 'SETTINGS:VIEW', scope: 'ALL' }] };

describe('home (ATT-01)', () => {
  it('tells the Super Admin to set the office location before staff can check in', async () => {
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: owner },
      'GET /api/v1/settings/office': { body: { officeStart: '08:00:00', officeEnd: '19:00:00', graceMin: 10, radiusM: 100, weeklyOff: ['SUNDAY'] } },
    });
    window.history.pushState({}, '', '/');
    render(<App />);
    expect(await screen.findByText(/office location is not set yet/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Set office location' })).toHaveAttribute('href', '/settings?tab=office');
  });

  it('shows nothing once the location is set', async () => {
    mockApi({
      'POST /api/v1/auth/refresh': { body: tokens() },
      'GET /api/v1/me': { body: owner },
      'GET /api/v1/settings/office': { body: { officeLat: 20.548, officeLng: 74.228, radiusM: 100 } },
    });
    window.history.pushState({}, '', '/');
    render(<App />);
    expect(await screen.findByText(/Welcome, Owner/)).toBeInTheDocument();
    await new Promise((r) => setTimeout(r, 50));
    expect(screen.queryByText(/office location is not set yet/)).not.toBeInTheDocument();
  });
});
