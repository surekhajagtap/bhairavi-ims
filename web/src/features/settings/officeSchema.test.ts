import { describe, expect, it } from 'vitest';

import { officeSchema, type OfficeForm } from './officeSchema';

const valid: OfficeForm = {
  officeLat: '20.6290',
  officeLng: '74.2005',
  radiusM: '100',
  officeStart: '10:00',
  officeEnd: '18:00',
  graceMin: '10',
  weeklyOff: ['SUNDAY'],
  alertLeadDays: '2',
  morningAlertTime: '09:00',
};

describe('office settings form', () => {
  it('accepts valid settings', () => {
    expect(officeSchema.safeParse(valid).success).toBe(true);
  });

  it('rejects end before start (OFFICE_HOURS_INVALID)', () => {
    const r = officeSchema.safeParse({ ...valid, officeEnd: '09:00' });
    expect(r.success).toBe(false);
    expect(r.error!.issues[0].path).toEqual(['officeEnd']);
  });

  it('rejects all seven days off (WEEKLY_OFF_INVALID)', () => {
    const all = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'] as const;
    expect(officeSchema.safeParse({ ...valid, weeklyOff: [...all] }).success).toBe(false);
  });

  it('applies the server ranges', () => {
    expect(officeSchema.safeParse({ ...valid, radiusM: '5' }).success).toBe(false);
    expect(officeSchema.safeParse({ ...valid, graceMin: '1.5' }).success).toBe(false);
    expect(officeSchema.safeParse({ ...valid, officeLat: '91' }).success).toBe(false);
    expect(officeSchema.safeParse({ ...valid, alertLeadDays: '31' }).success).toBe(false);
  });
});
