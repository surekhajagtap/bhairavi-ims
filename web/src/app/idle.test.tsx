import { act, render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';

import { session } from '../api/session';
import { employeeMe, mockApi, tokens } from '../test/mockApi';
import { App } from './App';
import { IDLE_TIMEOUT_MS } from './auth';

afterEach(() => {
  vi.useRealTimers();
  session.setAccessToken(null);
  vi.unstubAllGlobals();
});

describe('idle timeout (AUTH-04)', () => {
  it('logs out after 30 minutes without activity', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    const calls = mockApi({
      'POST /api/v1/auth/refresh': { body: tokens(60 * 60 * 1000) },
      'GET /api/v1/me': { body: employeeMe },
      'POST /api/v1/auth/logout': { status: 204 },
    });
    window.history.pushState({}, '', '/');
    render(<App />);
    expect(await screen.findByText('Welcome, Asha')).toBeInTheDocument();
    await act(async () => {}); // let the page finish starting, so the idle clock runs from now, not from the first jump

    await act(async () => {
      vi.advanceTimersByTime(IDLE_TIMEOUT_MS - 60_000);
    });
    expect(screen.getByText('Welcome, Asha')).toBeInTheDocument();

    await act(async () => {
      vi.advanceTimersByTime(90_000);
    });
    expect(await screen.findByText('You were logged out after 30 minutes without activity.')).toBeInTheDocument();
    expect(calls.some((c) => c.path === '/api/v1/auth/logout')).toBe(true);
  });
});
