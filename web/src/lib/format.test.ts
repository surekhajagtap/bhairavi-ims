import { describe, expect, it } from 'vitest';

import { formatDate, formatDateTime, hhmm } from './format';

describe('format', () => {
  it('shows UTC timestamps in IST', () => {
    expect(formatDateTime('2026-12-04T04:30:00Z')).toBe('04/12/2026 10:00 AM');
    expect(formatDateTime('2026-12-04T20:00:00Z')).toBe('05/12/2026 01:30 AM');
  });

  it('shows business dates without shifting the day', () => {
    expect(formatDate('2027-01-26')).toBe('26/01/2027');
  });

  it('trims seconds from times', () => {
    expect(hhmm('10:00:00')).toBe('10:00');
    expect(hhmm('09:30')).toBe('09:30');
    expect(hhmm(undefined)).toBe('');
  });
});
