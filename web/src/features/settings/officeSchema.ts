import { z } from 'zod';

import type { DayName } from './api';

export const DAYS: { value: DayName; label: string }[] = [
  { value: 'MONDAY', label: 'Mon' },
  { value: 'TUESDAY', label: 'Tue' },
  { value: 'WEDNESDAY', label: 'Wed' },
  { value: 'THURSDAY', label: 'Thu' },
  { value: 'FRIDAY', label: 'Fri' },
  { value: 'SATURDAY', label: 'Sat' },
  { value: 'SUNDAY', label: 'Sun' },
];

const num = (label: string, min: number, max: number) =>
  z
    .string()
    .trim()
    .min(1, `Enter ${label}`)
    .refine((s) => !Number.isNaN(Number(s)), `Enter a number`)
    .refine((s) => Number(s) >= min && Number(s) <= max, `Must be between ${min} and ${max}`);

const int = (label: string, min: number, max: number) =>
  num(label, min, max).refine((s) => Number.isInteger(Number(s)), 'Enter a whole number');

const time = (label: string) => z.string().regex(/^\d{2}:\d{2}$/, `Enter ${label}`);

/** Mirrors SettingsDtos.OfficeRequest and SettingsService.updateOffice checks. Numbers are kept as text in the form. */
export const officeSchema = z
  .object({
    officeLat: num('latitude', -90, 90),
    officeLng: num('longitude', -180, 180),
    radiusM: int('the radius', 10, 5000),
    officeStart: time('the start time'),
    officeEnd: time('the end time'),
    graceMin: int('grace minutes', 0, 240),
    weeklyOff: z.array(z.enum(['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'])).max(6, 'At least one day must be a working day'),
    alertLeadDays: int('days', 0, 30),
    morningAlertTime: time('the alert time'),
  })
  .refine((v) => v.officeStart < v.officeEnd, { path: ['officeEnd'], message: 'End time must be after the start time' });

export type OfficeForm = z.infer<typeof officeSchema>;
